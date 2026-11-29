package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.ContractExpiryContentFormatter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationQueueStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.PaymentConfirmedContentFormatter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.PaymentReminderContentFormatter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.PaymentReminderCandidate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository.ContractExpiryCandidate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
public class NotificationServiceImpl implements NotificationService {
    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int BATCH_SIZE = 200;

    private final InvoiceRepository invoiceRepository;
    private final RentalContractRepository rentalContractRepository;
    private final HostNotificationSettingsRepository hostSettingsRepository;
    private final NotificationQueueStore queueStore;
    private final AuthProperties authProperties;
    private final ObjectMapper json;
    private final Clock clock;
    private final int maxOverdueReminders;

    public NotificationServiceImpl(InvoiceRepository invoiceRepository,
                                   HostNotificationSettingsRepository hostSettingsRepository,
                                   NotificationQueueStore queueStore,
                                   AuthProperties authProperties,
                                   ObjectMapper json,
                                   Clock clock,
                                   int maxOverdueReminders) {
        this(invoiceRepository, null, hostSettingsRepository, queueStore, authProperties, json, clock, maxOverdueReminders);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public NotificationServiceImpl(InvoiceRepository invoiceRepository,
                                   RentalContractRepository rentalContractRepository,
                                   HostNotificationSettingsRepository hostSettingsRepository,
                                   NotificationQueueStore queueStore,
                                   AuthProperties authProperties,
                                   ObjectMapper json,
                                   Clock clock,
                                   @Value("${app.notifications.max-overdue-reminders:10}") int maxOverdueReminders) {
        this.invoiceRepository = invoiceRepository;
        this.rentalContractRepository = rentalContractRepository;
        this.hostSettingsRepository = hostSettingsRepository;
        this.queueStore = queueStore;
        this.authProperties = authProperties;
        this.json = json;
        this.clock = clock;
        this.maxOverdueReminders = Math.max(1, maxOverdueReminders);
    }

    @Override
    public PaymentReminderSummary schedulePaymentReminders(LocalDate referenceDate) {
        LocalDate effectiveDate = referenceDate != null ? referenceDate : LocalDate.now(clock.withZone(VN_ZONE));
        Instant now = clock.instant();
        String frontendOrigin = authProperties != null ? authProperties.frontendOrigin() : "";

        int scanned = 0;
        int paymentDueCreated = 0;
        int overdueCreated = 0;
        int skippedDuplicate = 0;
        int skippedNoContact = 0;

        int offset = 0;
        while (true) {
            List<PaymentReminderCandidate> batch = invoiceRepository.findPaymentReminderCandidates(BATCH_SIZE, offset);
            if (batch == null || batch.isEmpty()) {
                break;
            }
            scanned += batch.size();

            Map<UUID, HostNotificationSettings> settingsByHost = loadHostSettings(batch);

            for (PaymentReminderCandidate candidate : batch) {
                long total = extractIssuedTotal(candidate.getIssuedSnapshot());
                long remaining = Math.max(0L, total - candidate.getPaidAmount());
                if (remaining <= 0L || candidate.getDueDate() == null) {
                    continue;
                }

                HostNotificationSettings settings = settingsByHost.getOrDefault(
                    candidate.getHostId(), HostNotificationSettings.defaults(candidate.getHostId())
                );

                long daysUntilDue = ChronoUnit.DAYS.between(effectiveDate, candidate.getDueDate());
                if (daysUntilDue >= 0) {
                    if (!settings.isPaymentReminderEnabled()) {
                        continue;
                    }
                    int reminderDay = settings.getPaymentReminderDays();
                    if (daysUntilDue != reminderDay) {
                        continue;
                    }

                    boolean hasInApp = candidate.getCustomerAccountId() != null;
                    boolean hasEmail = settings.isEmailEnabled() && hasValidEmail(candidate.getCustomerEmail());
                    if (!hasInApp && !hasEmail) {
                        log.warn("UC62 bỏ qua nhắc hạn PAYMENT_DUE cho hóa đơn {}: khách thuê {} không có Account và Email hợp lệ.",
                            candidate.getInvoiceId(), candidate.getCustomerId());
                        skippedNoContact++;
                        continue;
                    }

                    String eventKey = "PAYMENT_DUE:" + candidate.getInvoiceId() + ":" + reminderDay;
                    var formatted = PaymentReminderContentFormatter.formatPaymentDue(
                        candidate.getInvoiceId(),
                        candidate.getInvoiceNumber(),
                        candidate.getRoomCode(),
                        candidate.getBuildingName(),
                        candidate.getCustomerFullName(),
                        remaining,
                        candidate.getDueDate(),
                        daysUntilDue,
                        candidate.getPaymentReference(),
                        frontendOrigin
                    );

                    boolean inserted = queueStore.enqueueIsolated(
                        "PAYMENT_DUE",
                        candidate.getHostId(),
                        candidate.getInvoiceId(),
                        candidate.getCustomerId(),
                        candidate.getCustomerAccountId(),
                        hasEmail ? candidate.getCustomerEmail().trim() : null,
                        eventKey,
                        formatted.title(),
                        formatted.plainBody(),
                        formatted.actionUrl(),
                        hasInApp,
                        hasEmail,
                        now
                    );
                    if (inserted) {
                        paymentDueCreated++;
                    } else {
                        skippedDuplicate++;
                    }
                } else {
                    if (!settings.isOverdueAlertEnabled()) {
                        continue;
                    }
                    long overdueDays = ChronoUnit.DAYS.between(candidate.getDueDate(), effectiveDate);
                    if (!matchesOverdueFrequencyCap(overdueDays)) {
                        continue;
                    }
                    long alreadySent = queueStore.countByInvoiceAndType(candidate.getInvoiceId(), "OVERDUE");
                    if (alreadySent >= maxOverdueReminders) {
                        continue;
                    }

                    boolean hasInApp = candidate.getCustomerAccountId() != null;
                    boolean hasEmail = settings.isEmailEnabled() && hasValidEmail(candidate.getCustomerEmail());
                    if (!hasInApp && !hasEmail) {
                        log.warn("UC62 bỏ qua cảnh báo quá hạn OVERDUE cho hóa đơn {}: khách thuê {} không có Account và Email hợp lệ.",
                            candidate.getInvoiceId(), candidate.getCustomerId());
                        skippedNoContact++;
                        continue;
                    }

                    String eventKey = "OVERDUE:" + candidate.getInvoiceId() + ":" + effectiveDate;
                    var formatted = PaymentReminderContentFormatter.formatOverdue(
                        candidate.getInvoiceId(),
                        candidate.getInvoiceNumber(),
                        candidate.getRoomCode(),
                        candidate.getBuildingName(),
                        candidate.getCustomerFullName(),
                        remaining,
                        candidate.getDueDate(),
                        overdueDays,
                        candidate.getPaymentReference(),
                        frontendOrigin
                    );

                    boolean inserted = queueStore.enqueueIsolated(
                        "OVERDUE",
                        candidate.getHostId(),
                        candidate.getInvoiceId(),
                        candidate.getCustomerId(),
                        candidate.getCustomerAccountId(),
                        hasEmail ? candidate.getCustomerEmail().trim() : null,
                        eventKey,
                        formatted.title(),
                        formatted.plainBody(),
                        formatted.actionUrl(),
                        hasInApp,
                        hasEmail,
                        now
                    );
                    if (inserted) {
                        overdueCreated++;
                    } else {
                        skippedDuplicate++;
                    }
                }
            }

            if (batch.size() < BATCH_SIZE) {
                break;
            }
            offset += BATCH_SIZE;
        }

        int totalCreated = paymentDueCreated + overdueCreated;
        log.info("UC62 schedulePaymentReminders({}) hoàn tất: quét={} hóa đơn, tạo={} thông báo (PAYMENT_DUE={}, OVERDUE={}), trùng={}, thiếu liên hệ={}",
            effectiveDate, scanned, totalCreated, paymentDueCreated, overdueCreated, skippedDuplicate, skippedNoContact);
        return new PaymentReminderSummary(effectiveDate, scanned, paymentDueCreated, overdueCreated, skippedDuplicate, skippedNoContact);
    }

    @Override
    public ContractExpirySummary scheduleContractExpiryReminders(LocalDate referenceDate) {
        LocalDate effectiveDate = referenceDate != null ? referenceDate : LocalDate.now(clock.withZone(VN_ZONE));
        if (rentalContractRepository == null) {
            return new ContractExpirySummary(effectiveDate, 0, 0, 0, 0, 0);
        }
        Instant now = clock.instant();
        String frontendOrigin = authProperties != null ? authProperties.frontendOrigin() : "";

        int scanned = 0;
        int created = 0;
        int skippedDisabledHost = 0;
        int skippedDuplicate = 0;
        int skippedNoContact = 0;

        int offset = 0;
        while (true) {
            List<ContractExpiryCandidate> batch = rentalContractRepository.findActiveContractExpiryCandidates(BATCH_SIZE, offset);
            if (batch == null || batch.isEmpty()) {
                break;
            }
            scanned += batch.size();

            Set<UUID> hostIds = batch.stream()
                .map(ContractExpiryCandidate::getHostId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
            Map<UUID, HostNotificationSettings> settingsByHost = loadHostSettingsByIds(hostIds);

            for (ContractExpiryCandidate candidate : batch) {
                if (candidate.getEndDate() == null) {
                    continue;
                }
                HostNotificationSettings settings = settingsByHost.getOrDefault(
                    candidate.getHostId(), HostNotificationSettings.defaults(candidate.getHostId())
                );
                if (!settings.isContractReminderEnabled()) {
                    skippedDisabledHost++;
                    continue;
                }

                Set<Long> milestones = parseReminderDays(settings.getContractReminderDays());
                if (milestones.isEmpty()) {
                    continue;
                }

                LocalDate effectiveEndDate = resolveEffectiveEndDate(candidate.getEndDate(), candidate.getMaxAmendmentEndDate());
                long daysUntilExpiry = ChronoUnit.DAYS.between(effectiveDate, effectiveEndDate);
                if (!milestones.contains(daysUntilExpiry)) {
                    continue;
                }

                boolean hasInApp = candidate.getHostAccountId() != null;
                boolean hasEmail = settings.isEmailEnabled() && hasValidEmail(candidate.getHostEmail());
                if (!hasInApp && !hasEmail) {
                    log.warn("UC64 bỏ qua nhắc hợp đồng {}: Host {} không có tài khoản và email hợp lệ.",
                        candidate.getContractId(), candidate.getHostId());
                    skippedNoContact++;
                    continue;
                }

                String eventKey = "CONTRACT_EXPIRY:" + candidate.getContractId() + ":" + effectiveEndDate + ":" + daysUntilExpiry;
                var formatted = ContractExpiryContentFormatter.format(
                    candidate.getContractId(),
                    candidate.getContractNumber(),
                    candidate.getRoomCode(),
                    candidate.getBuildingName(),
                    candidate.getCustomerFullName(),
                    effectiveEndDate,
                    daysUntilExpiry,
                    candidate.getDepositRequired(),
                    frontendOrigin
                );

                boolean inserted = queueStore.enqueueIsolated(
                    "CONTRACT_EXPIRY",
                    candidate.getHostId(),
                    null,
                    null,
                    hasInApp ? candidate.getHostAccountId() : null,
                    hasEmail ? candidate.getHostEmail().trim() : null,
                    eventKey,
                    formatted.title(),
                    formatted.plainBody(),
                    formatted.actionUrl(),
                    hasInApp,
                    hasEmail,
                    now
                );
                if (inserted) {
                    created++;
                } else {
                    skippedDuplicate++;
                }
            }

            if (batch.size() < BATCH_SIZE) {
                break;
            }
            offset += BATCH_SIZE;
        }

        log.info("UC64 scheduleContractExpiryReminders({}) hoàn tất: quét={} hợp đồng, tạo={} thông báo, hostTắt={}, trùng={}, thiếuLiênHệ={}",
            effectiveDate, scanned, created, skippedDisabledHost, skippedDuplicate, skippedNoContact);
        return new ContractExpirySummary(effectiveDate, scanned, created, skippedDisabledHost, skippedDuplicate, skippedNoContact);
    }

    private LocalDate resolveEffectiveEndDate(LocalDate contractEndDate, LocalDate maxAmendmentEndDate) {
        if (maxAmendmentEndDate != null && maxAmendmentEndDate.isAfter(contractEndDate)) {
            return maxAmendmentEndDate;
        }
        return contractEndDate;
    }

    private Set<Long> parseReminderDays(String raw) {
        Set<Long> days = new HashSet<>();
        if (raw == null || raw.isBlank()) {
            return days;
        }
        for (String token : raw.split(",")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                try {
                    long val = Long.parseLong(trimmed);
                    if (val >= 0L) {
                        days.add(val);
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore malformed milestone entries
                }
            }
        }
        return days;
    }

    private Map<UUID, HostNotificationSettings> loadHostSettingsByIds(Set<UUID> hostIds) {
        Map<UUID, HostNotificationSettings> result = new HashMap<>();
        if (hostIds == null || hostIds.isEmpty()) {
            return result;
        }
        List<HostNotificationSettings> loaded = hostSettingsRepository.findAllById(hostIds);
        if (loaded != null) {
            for (HostNotificationSettings item : loaded) {
                result.put(item.getHostId(), item);
            }
        }
        return result;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onPaymentConfirmed(PaymentConfirmedEvent event) {
        notifyPaymentConfirmed(event);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public UUID notifyPaymentConfirmed(PaymentConfirmedEvent event) {
        if (event == null || event.paymentId() == null) {
            return null;
        }
        String eventKey = "PAYMENT_CONFIRMED:" + event.paymentId();
        // Pre-check before INSERT so PostgreSQL never enters aborted-transaction state on duplicate webhook/retry
        if (queueStore.existsByEventKeyOrPaymentId(eventKey, event.paymentId())) {
            log.info("UC63 idempotent skip: thông báo cho paymentId={} đã tồn tại.", event.paymentId());
            return null;
        }

        var contact = queueStore.findCustomerContact(event.customerId());
        var settings = event.hostId() != null
            ? hostSettingsRepository.getOrDefault(event.hostId())
            : HostNotificationSettings.defaults(null);

        boolean hasInApp = contact != null && contact.accountId() != null;
        boolean hasEmail = settings.isEmailEnabled() && contact != null && hasValidEmail(contact.email());

        if (!hasInApp && !hasEmail) {
            log.warn("UC63 bỏ qua gửi thông báo xác nhận thanh toán cho paymentId={}: khách thuê {} không có Account và Email hợp lệ.",
                event.paymentId(), event.customerId());
            return null;
        }

        String frontendOrigin = authProperties != null ? authProperties.frontendOrigin() : "";
        var formatted = PaymentConfirmedContentFormatter.format(event, frontendOrigin);
        Instant now = clock.instant();

        return queueStore.enqueuePaymentConfirmedInCurrentTx(
            event.paymentId(),
            event.hostId(),
            event.invoiceId(),
            event.customerId(),
            hasInApp ? contact.accountId() : null,
            hasEmail ? contact.email().trim() : null,
            eventKey,
            formatted.title(),
            formatted.plainBody(),
            formatted.actionUrl(),
            hasInApp,
            hasEmail,
            now
        );
    }

    private boolean matchesOverdueFrequencyCap(long overdueDays) {
        return overdueDays == 1L || (overdueDays > 0L && overdueDays % 3L == 0L);
    }

    private Map<UUID, HostNotificationSettings> loadHostSettings(List<PaymentReminderCandidate> batch) {
        Set<UUID> hostIds = batch.stream()
            .map(PaymentReminderCandidate::getHostId)
            .filter(id -> id != null)
            .collect(Collectors.toSet());
        Map<UUID, HostNotificationSettings> result = new HashMap<>();
        if (hostIds.isEmpty()) {
            return result;
        }
        List<HostNotificationSettings> loaded = hostSettingsRepository.findAllById(hostIds);
        if (loaded != null) {
            for (HostNotificationSettings item : loaded) {
                result.put(item.getHostId(), item);
            }
        }
        return result;
    }

    private boolean hasValidEmail(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        String trimmed = email.trim();
        int at = trimmed.indexOf('@');
        return at > 0 && at < trimmed.length() - 1;
    }

    private long extractIssuedTotal(String issuedSnapshot) {
        if (issuedSnapshot == null || issuedSnapshot.isBlank()) {
            return 0L;
        }
        try {
            var root = json.readTree(issuedSnapshot);
            if (root.has("total")) {
                return root.get("total").asLong(0L);
            }
            if (root.has("calculation") && root.get("calculation").has("total")) {
                return root.get("calculation").get("total").asLong(0L);
            }
        } catch (Exception ignored) {
            return 0L;
        }
        return 0L;
    }
}
