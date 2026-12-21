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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ManualNotificationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.BillingDueContentFormatter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.ContractExpiryContentFormatter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.ManualNotificationSanitizer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationQueueStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationQueueStore.ManualRecipientDispatch;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationQueueStore.UniqueRecipient;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.PaymentConfirmedContentFormatter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.PaymentReminderContentFormatter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.PaymentReminderCandidate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository.BillingDueCandidate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository.ContractExpiryCandidate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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

    @Override
    public BillingDueSummary scheduleBillingDueReminders(LocalDate at) {
        LocalDate effectiveDate = at != null ? at : LocalDate.now(clock.withZone(VN_ZONE));
        if (rentalContractRepository == null) {
            return new BillingDueSummary(effectiveDate, 0, 0, 0, 0, 0, 0, 0);
        }
        Instant now = clock.instant();
        String frontendOrigin = authProperties != null ? authProperties.frontendOrigin() : "";

        int scanned = 0;
        int createdNewBilling = 0;
        int createdDraftReview = 0;
        int skippedIssued = 0;
        int skippedDisabledHost = 0;
        int skippedDuplicate = 0;
        int skippedNoContact = 0;

        int offset = 0;
        while (true) {
            List<BillingDueCandidate> batch = rentalContractRepository.findActiveBillingDueCandidates(effectiveDate, BATCH_SIZE, offset);
            if (batch == null || batch.isEmpty()) {
                break;
            }
            scanned += batch.size();

            Set<UUID> hostIds = batch.stream()
                .map(BillingDueCandidate::getHostId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
            Map<UUID, HostNotificationSettings> settingsByHost = loadHostSettingsByIds(hostIds);

            for (BillingDueCandidate candidate : batch) {
                if (candidate.getStartDate() == null || candidate.getBillingAnchor() == null || candidate.getCycleMonths() == null) {
                    continue;
                }
                HostNotificationSettings settings = settingsByHost.getOrDefault(
                    candidate.getHostId(), HostNotificationSettings.defaults(candidate.getHostId())
                );
                if (!settings.isBillingReminderEnabled()) {
                    skippedDisabledHost++;
                    continue;
                }

                int anchor = Math.max(1, Math.min(31, candidate.getBillingAnchor()));
                int cycleMonths = Math.max(1, candidate.getCycleMonths());
                if (!isBillingCycleStart(effectiveDate, candidate.getStartDate(), candidate.getEndDate(), anchor, cycleMonths)) {
                    continue;
                }

                LocalDate cycleStart = effectiveDate;
                LocalDate cycleEnd = computeCycleEnd(cycleStart, candidate.getEndDate(), anchor, cycleMonths);

                var invoiceStatusOpt = rentalContractRepository.findActivePeriodInvoiceStatus(candidate.getContractId(), cycleStart);
                UUID draftInvoiceId = null;
                boolean isDraft = false;
                if (invoiceStatusOpt.isPresent()) {
                    String lifecycle = invoiceStatusOpt.get().getLifecycle();
                    if ("ISSUED".equals(lifecycle)) {
                        skippedIssued++;
                        continue;
                    }
                    if ("DRAFT".equals(lifecycle)) {
                        isDraft = true;
                        draftInvoiceId = invoiceStatusOpt.get().getInvoiceId();
                    }
                }

                boolean hasInApp = candidate.getHostAccountId() != null;
                boolean hasEmail = settings.isEmailEnabled() && hasValidEmail(candidate.getHostEmail());
                if (!hasInApp && !hasEmail) {
                    log.warn("UC65 bỏ qua nhắc lập hóa đơn hợp đồng {}: Host {} không có tài khoản và email hợp lệ.",
                        candidate.getContractId(), candidate.getHostId());
                    skippedNoContact++;
                    continue;
                }

                String eventKey = "BILLING_DUE:" + candidate.getContractId() + ":" + cycleStart;
                if (queueStore.existsByEventKey(eventKey)) {
                    skippedDuplicate++;
                    continue;
                }

                var formatted = isDraft
                    ? BillingDueContentFormatter.formatDraftReview(
                        draftInvoiceId,
                        candidate.getContractNumber(),
                        candidate.getRoomCode(),
                        candidate.getBuildingName(),
                        candidate.getCustomerFullName(),
                        cycleStart,
                        cycleEnd,
                        frontendOrigin
                    )
                    : BillingDueContentFormatter.formatNewBilling(
                        candidate.getContractNumber(),
                        candidate.getRoomCode(),
                        candidate.getBuildingName(),
                        candidate.getCustomerFullName(),
                        cycleStart,
                        cycleEnd,
                        frontendOrigin
                    );

                boolean inserted = queueStore.enqueueIsolated(
                    "BILLING_DUE",
                    candidate.getHostId(),
                    draftInvoiceId,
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
                    if (isDraft) {
                        createdDraftReview++;
                    } else {
                        createdNewBilling++;
                    }
                } else {
                    skippedDuplicate++;
                }
            }

            if (batch.size() < BATCH_SIZE) {
                break;
            }
            offset += BATCH_SIZE;
        }

        log.info("UC65 scheduleBillingDueReminders({}) hoàn tất: quét={} hợp đồng, tạoMới={}, nhắcNháp={}, bỏQuaIssued={}, hostTắt={}, trùng={}, thiếuLiênHệ={}",
            effectiveDate, scanned, createdNewBilling, createdDraftReview, skippedIssued, skippedDisabledHost, skippedDuplicate, skippedNoContact);
        return new BillingDueSummary(effectiveDate, scanned, createdNewBilling, createdDraftReview,
            skippedIssued, skippedDisabledHost, skippedDuplicate, skippedNoContact);
    }

    private boolean isBillingCycleStart(LocalDate at, LocalDate startDate, LocalDate endDate, int billingAnchor, int cycleMonths) {
        if (at.isBefore(startDate)) {
            return false;
        }
        if (endDate != null && at.isAfter(endDate)) {
            return false;
        }
        int normalizedDay = Math.min(billingAnchor, at.lengthOfMonth());
        if (at.getDayOfMonth() != normalizedDay) {
            return false;
        }
        long monthsBetween = ChronoUnit.MONTHS.between(YearMonth.from(startDate), YearMonth.from(at));
        return monthsBetween >= 0L && (monthsBetween % cycleMonths == 0L);
    }

    private LocalDate computeCycleEnd(LocalDate cycleStart, LocalDate contractEndDate, int billingAnchor, int cycleMonths) {
        YearMonth nextYm = YearMonth.from(cycleStart).plusMonths(cycleMonths);
        LocalDate nextStart = nextYm.atDay(Math.min(billingAnchor, nextYm.lengthOfMonth()));
        LocalDate cycleEnd = nextStart.minusDays(1);
        if (contractEndDate != null && cycleEnd.isAfter(contractEndDate)) {
            return contractEndDate;
        }
        return cycleEnd;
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

    @Override
    @Transactional(readOnly = true)
    public ManualNotificationPreviewResult previewManual(UUID hostId, RecipientTarget target) {
        var resolved = resolveManualRecipients(hostId, target);
        List<RecipientSummary> summaries = resolved.deliverable().stream()
            .map(d -> new RecipientSummary(
                d.customerId(),
                resolved.names().getOrDefault(d.customerId(), ""),
                d.queueEmail() ? d.email() : null,
                d.queueInApp(),
                d.queueEmail()
            ))
            .toList();
        return new ManualNotificationPreviewResult(summaries.size(), resolved.skippedNoContact(), summaries);
    }

    @Override
    @Transactional
    public ManualNotificationSendResult manual(UUID hostId, RecipientTarget target, String title, String body) {
        if (title == null || title.isBlank() || title.length() > 255
                || body == null || body.isBlank() || body.length() > 5000) {
            throw ManualNotificationException.contentInvalid("Tiêu đề hoặc nội dung thông báo không hợp lệ.");
        }
        String sanitizedTitle = ManualNotificationSanitizer.sanitizeTitle(title);
        String sanitizedBody = ManualNotificationSanitizer.sanitizeBody(body);
        if (sanitizedTitle.isBlank() || sanitizedBody.isBlank()) {
            throw ManualNotificationException.contentInvalid("Tiêu đề hoặc nội dung thông báo không hợp lệ.");
        }

        var resolved = resolveManualRecipients(hostId, target);
        if (resolved.deliverable().isEmpty()) {
            throw ManualNotificationException.recipientsEmpty();
        }

        Instant now = clock.instant();
        UUID notificationId = queueStore.enqueueManualNotification(
            hostId, sanitizedTitle, sanitizedBody, resolved.deliverable(), now
        );
        log.info("UC66 manual notification {} created by host {}: recipients={}, skippedNoContact={}",
            notificationId, hostId, resolved.deliverable().size(), resolved.skippedNoContact());
        return new ManualNotificationSendResult(notificationId, resolved.deliverable().size(), resolved.skippedNoContact(), now);
    }

    private record ResolvedManualRecipients(List<ManualRecipientDispatch> deliverable,
                                            Map<UUID, String> names,
                                            int skippedNoContact) {}

    private ResolvedManualRecipients resolveManualRecipients(UUID hostId, RecipientTarget target) {
        if (target == null || target.targetType() == null) {
            throw ManualNotificationException.contentInvalid("Phạm vi người nhận không hợp lệ.");
        }
        RecipientTargetType type = target.targetType();
        UUID targetId = target.targetId();
        LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));

        List<UniqueRecipient> raw;
        switch (type) {
            case CUSTOMER -> {
                if (targetId == null || !queueStore.hostOwnsCustomer(hostId, targetId)) {
                    throw ManualNotificationException.targetNotFound();
                }
                raw = queueStore.findActiveRecipientsForCustomer(hostId, targetId);
            }
            case ROOM -> {
                if (targetId == null || !queueStore.hostOwnsRoom(hostId, targetId)) {
                    throw ManualNotificationException.targetNotFound();
                }
                raw = queueStore.findActiveRecipientsForRoom(hostId, targetId, today);
            }
            case BUILDING -> {
                if (targetId == null || !queueStore.hostOwnsBuilding(hostId, targetId)) {
                    throw ManualNotificationException.targetNotFound();
                }
                raw = queueStore.findActiveRecipientsForBuilding(hostId, targetId, today);
            }
            case ALL_CUSTOMERS -> raw = queueStore.findActiveRecipientsForAllCustomers(hostId);
            default -> throw ManualNotificationException.contentInvalid("Phạm vi người nhận không hợp lệ.");
        }

        // Deduplicate by Customer.id (supports customers without Account who still have valid Email)
        Map<UUID, UniqueRecipient> uniqueByCustomer = new LinkedHashMap<>();
        if (raw != null) {
            for (UniqueRecipient item : raw) {
                if (item != null && item.customerId() != null) {
                    uniqueByCustomer.putIfAbsent(item.customerId(), item);
                }
            }
        }

        HostNotificationSettings settings = hostSettingsRepository.getOrDefault(hostId);
        boolean emailEnabled = settings.isEmailEnabled();

        List<ManualRecipientDispatch> deliverable = new ArrayList<>();
        Map<UUID, String> names = new HashMap<>();
        int skippedNoContact = 0;

        for (UniqueRecipient rec : uniqueByCustomer.values()) {
            boolean hasInApp = rec.accountId() != null;
            boolean hasEmail = emailEnabled && hasValidEmail(rec.email());
            if (!hasInApp && !hasEmail) {
                skippedNoContact++;
                continue;
            }
            names.put(rec.customerId(), rec.fullName() != null ? rec.fullName() : "");
            deliverable.add(new ManualRecipientDispatch(
                rec.customerId(),
                rec.accountId(),
                hasEmail ? rec.email().trim() : null,
                hasInApp,
                hasEmail
            ));
        }
        return new ResolvedManualRecipients(deliverable, names, skippedNoContact);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onPaymentConfirmed(PaymentConfirmedEvent event) {
        doNotifyPaymentConfirmed(event);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public UUID notifyPaymentConfirmed(PaymentConfirmedEvent event) {
        return doNotifyPaymentConfirmed(event);
    }

    private UUID doNotifyPaymentConfirmed(PaymentConfirmedEvent event) {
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

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public UUID notifyPaymentProofRejected(PaymentProofRejectedEvent event) {
        if (event == null || event.proofId() == null) {
            return null;
        }
        String eventKey = "PAYMENT_PROOF_REJECTED:" + event.proofId();
        if (queueStore.existsByEventKey(eventKey)) {
            log.info("UC46 idempotent skip: thông báo từ chối biên lai proofId={} đã tồn tại.", event.proofId());
            return null;
        }

        var contact = queueStore.findCustomerContact(event.customerId());
        var settings = event.hostId() != null
            ? hostSettingsRepository.getOrDefault(event.hostId())
            : HostNotificationSettings.defaults(null);

        boolean hasInApp = contact != null && contact.accountId() != null;
        boolean hasEmail = settings.isEmailEnabled() && contact != null && hasValidEmail(contact.email());
        if (!hasInApp && !hasEmail) {
            log.warn("UC46 bỏ qua gửi thông báo từ chối biên lai proofId={}: khách thuê {} không có Account và Email hợp lệ.",
                event.proofId(), event.customerId());
            return null;
        }

        String roomLabel = event.roomCode() != null && !event.roomCode().isBlank() ? event.roomCode() : "";
        String invoiceLabel = event.invoiceNumber() != null && !event.invoiceNumber().isBlank() ? event.invoiceNumber() : "";
        String title = "Biên lai chuyển khoản hóa đơn " + invoiceLabel + " bị từ chối";
        String body = "Biên lai thanh toán cho hóa đơn " + invoiceLabel
            + (roomLabel.isBlank() ? "" : " (Phòng " + roomLabel + ")")
            + " chưa được chủ trọ xác nhận. Lý do: " + event.reason()
            + ". Vui lòng kiểm tra lại giao dịch và tải lại biên lai hợp lệ.";
        String frontendOrigin = authProperties != null ? authProperties.frontendOrigin() : "";
        String actionUrl = event.invoiceId() != null
            ? (frontendOrigin == null ? "" : frontendOrigin.replaceAll("/+$", "")) + "/customer/invoices/" + event.invoiceId()
            : null;

        return queueStore.enqueueInCurrentTx(
            "PAYMENT_PROOF_REJECTED",
            event.hostId(),
            event.invoiceId(),
            event.customerId(),
            hasInApp ? contact.accountId() : null,
            hasEmail ? contact.email().trim() : null,
            eventKey,
            title,
            body,
            actionUrl,
            hasInApp,
            hasEmail,
            clock.instant()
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
