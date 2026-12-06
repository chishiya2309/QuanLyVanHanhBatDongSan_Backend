package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.BatchSendInvoiceRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.BatchSendPreviewRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.SendInvoiceRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.InvoiceDispatchException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.InvoiceDispatchContentFormatter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceDispatchLogRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceDispatchLogRepository.CustomerActiveChannelRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceNotificationOutboxRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.IssuanceContext;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDispatchService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PublicPaymentLinkService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

@Service
@Slf4j
public class InvoiceDispatchServiceImpl implements InvoiceDispatchService {
    public static final long COOLDOWN_SECONDS = 30L;
    public static final int MAX_CUSTOM_MESSAGE_LENGTH = 500;
    public static final int MAX_BATCH_SIZE = 100;
    public static final String CHANNEL_IN_APP = "IN_APP";
    public static final String CHANNEL_EMAIL = "EMAIL";
    private static final String PAID_RESEND_WARNING =
        "Hóa đơn này đã thanh toán đầy đủ. Bạn có muốn gửi lại thông tin hóa đơn để khách đối chiếu không?";
    private static final String DISPATCH_ACCEPTED_MESSAGE =
        "Yêu cầu gửi hóa đơn đã được tiếp nhận và đang chuyển phát.";
    private static final Pattern EMAIL_PATTERN =
        Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Document.OutputSettings PLAIN_TEXT_OUTPUT =
        new Document.OutputSettings().prettyPrint(false);

    private final ProvisionalAccess access;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceQueryRepository invoiceQueryRepository;
    private final InvoiceDispatchLogRepository dispatchLogRepository;
    private final InvoiceNotificationOutboxRepository outboxRepository;
    private final HostNotificationSettingsRepository hostSettingsRepository;
    private final PublicPaymentLinkService publicPaymentLinkService;
    private final ApplicationEventPublisher events;
    private final AuthProperties authProperties;
    private final ObjectMapper json;
    private final Clock clock;
    private final TransactionTemplate requiresNewTx;
    private final int maxAttempts;

    public InvoiceDispatchServiceImpl(ProvisionalAccess access,
                                      InvoiceRepository invoiceRepository,
                                      InvoiceQueryRepository invoiceQueryRepository,
                                      InvoiceDispatchLogRepository dispatchLogRepository,
                                      InvoiceNotificationOutboxRepository outboxRepository,
                                      HostNotificationSettingsRepository hostSettingsRepository,
                                      PublicPaymentLinkService publicPaymentLinkService,
                                      ApplicationEventPublisher events,
                                      AuthProperties authProperties,
                                      ObjectMapper json,
                                      Clock clock,
                                      PlatformTransactionManager transactionManager,
                                      @Value("${app.notifications.invoice-dispatch-max-attempts:4}") int maxAttempts) {
        this.access = access;
        this.invoiceRepository = invoiceRepository;
        this.invoiceQueryRepository = invoiceQueryRepository;
        this.dispatchLogRepository = dispatchLogRepository;
        this.outboxRepository = outboxRepository;
        this.hostSettingsRepository = hostSettingsRepository;
        this.publicPaymentLinkService = publicPaymentLinkService;
        this.events = events;
        this.authProperties = authProperties;
        this.json = json;
        this.clock = clock;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    @Transactional(readOnly = true)
    public SendInvoicePreviewResponse getSendPreview(UUID invoiceId) {
        Actor actor = access.require(AccountRole.HOST);
        IssuanceContext ctx = requireIssuedInvoice(invoiceId, actor);

        HostNotificationSettings settings = hostSettingsRepository.getOrDefault(actor.hostId());
        CustomerActiveChannelRow channelRow = dispatchLogRepository.findCustomerActiveChannels(ctx.getCustomerId()).orElse(null);
        ResolvedChannels resolved = resolveChannels(channelRow, settings);
        if (!resolved.hasAny()) {
            throw InvoiceDispatchException.noContactChannel();
        }

        InvoiceIssuanceService.Snapshot snapshot = parseSnapshot(ctx.getIssuedSnapshot());
        long total = extractTotal(ctx.getIssuedSnapshot(), snapshot);
        long paidAmount = invoiceRepository.sumConfirmedPayments(invoiceId, actor.hostId());
        long remaining = Math.max(0L, total - paidAmount);
        boolean isPaidFull = remaining == 0L;

        Instant now = clock.instant();
        Instant lastSentAt = resolveLastSentAt(invoiceId);
        long cooldownRemaining = computeCooldownRemainingSeconds(lastSentAt, now);

        List<CostSummaryLine> costSummary = snapshot == null || snapshot.lines() == null
            ? List.of()
            : snapshot.lines().stream()
                .map(l -> new CostSummaryLine(l.name(), l.quantity(), l.unitPrice(), l.amount()))
                .toList();

        LocalDate periodFrom = ctx.getFromDate() != null ? ctx.getFromDate() : ctx.getCycleStart();
        LocalDate periodTo = ctx.getToDate() != null ? ctx.getToDate() : ctx.getCycleEnd();
        String customerName = firstNonBlank(
            channelRow != null ? channelRow.getFullName() : null,
            ctx.getCustomerFullName(),
            snapshot != null && snapshot.customer() != null ? snapshot.customer().fullName() : null
        );
        String customerPhone = firstNonBlank(
            channelRow != null ? channelRow.getPhone() : null,
            ctx.getCustomerPhone(),
            snapshot != null && snapshot.customer() != null ? snapshot.customer().phone() : null
        );
        String customerEmail = firstNonBlank(
            channelRow != null ? channelRow.getEmail() : null,
            ctx.getCustomerEmail(),
            snapshot != null && snapshot.customer() != null ? snapshot.customer().email() : null
        );

        String defaultTitle = InvoiceDispatchContentFormatter.buildDefaultTitle(
            ctx.getInvoiceNumber(), ctx.getDueDate(), isPaidFull
        );

        return new SendInvoicePreviewResponse(
            invoiceId,
            ctx.getInvoiceNumber(),
            ctx.getRoomCode(),
            ctx.getBuildingName(),
            ctx.getCustomerId(),
            customerName,
            customerPhone,
            customerEmail,
            periodFrom,
            periodTo,
            ctx.getDueDate(),
            total,
            paidAmount,
            remaining,
            costSummary,
            new ChannelOptions(
                new ChannelOption(
                    resolved.inAppAvailable(),
                    resolved.inAppAvailable(),
                    resolved.inAppAvailable() ? customerName : null,
                    resolved.inAppDisabledReason()
                ),
                new ChannelOption(
                    resolved.emailAvailable(),
                    resolved.emailAvailable(),
                    resolved.emailAvailable() ? resolved.emailAddress() : null,
                    resolved.emailDisabledReason()
                )
            ),
            defaultTitle,
            MAX_CUSTOM_MESSAGE_LENGTH,
            isPaidFull,
            isPaidFull ? PAID_RESEND_WARNING : null,
            cooldownRemaining > 0L,
            cooldownRemaining,
            lastSentAt
        );
    }

    @Override
    @Transactional
    public SendInvoiceDispatchResponse sendInvoice(UUID invoiceId, SendInvoiceRequest request) {
        Actor actor = access.require(AccountRole.HOST);
        List<String> requestedChannels = request == null ? List.of() : request.channels();
        String rawMessage = request == null ? null : request.customMessage();
        boolean confirmPaidResend = request != null && Boolean.TRUE.equals(request.confirmPaidResend());
        return executeSingleDispatch(actor, invoiceId, requestedChannels, rawMessage, confirmPaidResend, false);
    }

    @Override
    @Transactional
    public SendInvoiceDispatchResponse sendInvoiceDefaultChannels(UUID invoiceId) {
        Actor actor = access.require(AccountRole.HOST);
        return executeSingleDispatch(actor, invoiceId, null, null, true, true);
    }

    @Override
    @Transactional(readOnly = true)
    public BatchSendPreviewResponse previewBatchSend(BatchSendPreviewRequest request) {
        Actor actor = access.require(AccountRole.HOST);
        List<UUID> uniqueIds = deduplicateIds(request == null ? List.of() : request.invoiceIds());
        if (uniqueIds.isEmpty()) {
            return new BatchSendPreviewResponse(0, 0, 0, MAX_CUSTOM_MESSAGE_LENGTH, List.of(), List.of());
        }

        HostNotificationSettings settings = hostSettingsRepository.getOrDefault(actor.hostId());
        Map<UUID, Instant> lastSentByInvoice = loadLastSentMap(uniqueIds);
        Instant now = clock.instant();

        Map<UUID, IssuanceContext> contextByInvoice = new LinkedHashMap<>();
        Set<UUID> customerIds = new LinkedHashSet<>();
        for (UUID invoiceId : uniqueIds) {
            invoiceRepository.findIssuanceContext(invoiceId, actor.hostId()).ifPresent(ctx -> {
                contextByInvoice.put(invoiceId, ctx);
                if (ctx.getCustomerId() != null) {
                    customerIds.add(ctx.getCustomerId());
                }
            });
        }

        Map<UUID, CustomerActiveChannelRow> channelByCustomer = new HashMap<>();
        if (!customerIds.isEmpty()) {
            for (CustomerActiveChannelRow row : dispatchLogRepository.findCustomerActiveChannelsByIds(customerIds)) {
                channelByCustomer.put(row.getCustomerId(), row);
            }
        }

        List<BatchEligibleItem> eligibleItems = new ArrayList<>();
        List<BatchSkippedItem> skippedItems = new ArrayList<>();

        for (UUID invoiceId : uniqueIds) {
            IssuanceContext ctx = contextByInvoice.get(invoiceId);
            if (ctx == null) {
                skippedItems.add(new BatchSkippedItem(
                    invoiceId, null, null, "NOT_FOUND_OR_FORBIDDEN",
                    "Hóa đơn không tồn tại hoặc ngoài phạm vi quản lý của Host."
                ));
                continue;
            }
            if (!"ISSUED".equals(ctx.getLifecycle())) {
                skippedItems.add(new BatchSkippedItem(
                    invoiceId, ctx.getInvoiceNumber(), ctx.getRoomCode(), "INVOICE_NOT_ISSUED",
                    "Hóa đơn đang ở trạng thái bản nháp, chưa phát hành chính thức."
                ));
                continue;
            }
            long total = extractTotal(ctx.getIssuedSnapshot(), parseSnapshot(ctx.getIssuedSnapshot()));
            long paidAmount = invoiceRepository.sumConfirmedPayments(invoiceId, actor.hostId());
            long remaining = Math.max(0L, total - paidAmount);
            if (remaining == 0L) {
                skippedItems.add(new BatchSkippedItem(
                    invoiceId, ctx.getInvoiceNumber(), ctx.getRoomCode(), "ALREADY_PAID",
                    "Hóa đơn đã thanh toán đầy đủ (dư nợ 0 VND)."
                ));
                continue;
            }
            ResolvedChannels resolved = resolveChannels(channelByCustomer.get(ctx.getCustomerId()), settings);
            if (!resolved.hasAny()) {
                skippedItems.add(new BatchSkippedItem(
                    invoiceId, ctx.getInvoiceNumber(), ctx.getRoomCode(), "NO_CHANNEL",
                    "Khách thuê chưa có tài khoản ứng dụng hoạt động hoặc email hợp lệ."
                ));
                continue;
            }
            long cooldownRemaining = computeCooldownRemainingSeconds(lastSentByInvoice.get(invoiceId), now);
            if (cooldownRemaining > 0L) {
                skippedItems.add(new BatchSkippedItem(
                    invoiceId, ctx.getInvoiceNumber(), ctx.getRoomCode(), "RATE_LIMITED",
                    "Vui lòng đợi thêm " + cooldownRemaining + " giây trước khi gửi lại hóa đơn này."
                ));
                continue;
            }
            eligibleItems.add(new BatchEligibleItem(
                invoiceId,
                ctx.getInvoiceNumber(),
                ctx.getRoomCode(),
                ctx.getBuildingName(),
                ctx.getCustomerFullName(),
                remaining,
                resolved.availableChannels(),
                false
            ));
        }

        return new BatchSendPreviewResponse(
            uniqueIds.size(),
            eligibleItems.size(),
            skippedItems.size(),
            MAX_CUSTOM_MESSAGE_LENGTH,
            eligibleItems,
            skippedItems
        );
    }

    @Override
    public BatchSendResultResponse sendInvoiceBatch(BatchSendInvoiceRequest request) {
        Actor actor = access.require(AccountRole.HOST);
        List<UUID> uniqueIds = deduplicateIds(request == null ? List.of() : request.invoiceIds());
        String sanitizedMessage = sanitizeCustomMessage(request == null ? null : request.customMessage());
        boolean includePaid = request != null && Boolean.TRUE.equals(request.includePaidInvoices());

        List<BatchSendItemResult> results = new ArrayList<>(uniqueIds.size());
        int queuedCount = 0;
        int skippedCount = 0;

        for (UUID invoiceId : uniqueIds) {
            BatchSendItemResult itemResult = requiresNewTx.execute(status -> {
                try {
                    IssuanceContext ctx = invoiceRepository.findIssuanceContext(invoiceId, actor.hostId()).orElse(null);
                    if (ctx == null) {
                        if (invoiceRepository.existsById(invoiceId)) {
                            recordSecurityAudit(actor, invoiceId);
                        }
                        return new BatchSendItemResult(
                            invoiceId, null, false, null, List.of(),
                            "NOT_FOUND_OR_FORBIDDEN",
                            "Hóa đơn không tồn tại hoặc ngoài phạm vi quản lý của Host."
                        );
                    }
                    SendInvoiceDispatchResponse dispatched = executeSingleDispatch(
                        actor, invoiceId, null, sanitizedMessage, includePaid, true
                    );
                    return new BatchSendItemResult(
                        invoiceId, ctx.getInvoiceNumber(), true,
                        dispatched.dispatchId(), dispatched.selectedChannels(), null, null
                    );
                } catch (InvoiceDispatchException ex) {
                    String number = invoiceRepository.findIssuanceContext(invoiceId, actor.hostId())
                        .map(IssuanceContext::getInvoiceNumber).orElse(null);
                    return new BatchSendItemResult(
                        invoiceId, number, false, null, List.of(),
                        ex.getCode(), ex.getMessage()
                    );
                }
            });
            if (itemResult != null) {
                results.add(itemResult);
                if (itemResult.queued()) {
                    queuedCount++;
                } else {
                    skippedCount++;
                }
            }
        }

        return new BatchSendResultResponse(uniqueIds.size(), queuedCount, skippedCount, results);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InvoiceDispatchHistoryItemResponse> getDispatchHistory(UUID invoiceId) {
        Actor actor = access.require(AccountRole.HOST);
        requireScopedInvoice(invoiceId, actor);

        List<InvoiceDispatchLog> logs = dispatchLogRepository.findByInvoiceIdAndHostIdOrderByCreatedAtDesc(
            invoiceId, actor.hostId()
        );
        if (logs.isEmpty()) {
            return List.of();
        }

        Set<UUID> senderIds = new LinkedHashSet<>();
        for (InvoiceDispatchLog item : logs) {
            if (item.getSentBy() != null) {
                senderIds.add(item.getSentBy());
            }
        }
        Map<UUID, String> senderNames = new HashMap<>();
        if (!senderIds.isEmpty()) {
            for (var row : dispatchLogRepository.findAccountDisplayNames(senderIds)) {
                senderNames.put(row.getAccountId(), row.getDisplayName());
            }
        }

        return logs.stream()
            .map(item -> new InvoiceDispatchHistoryItemResponse(
                item.getId(),
                item.getCreatedAt(),
                item.getSentBy(),
                senderNames.getOrDefault(item.getSentBy(), "Chủ nhà"),
                item.getSelectedChannels() == null ? List.of() : List.copyOf(item.getSelectedChannels()),
                item.getCustomMessage(),
                item.isPaidResend(),
                item.getStatus().name(),
                item.getChannelStates() == null ? Map.of() : Map.copyOf(item.getChannelStates()),
                item.getAttemptCount(),
                item.getLastError(),
                item.getUpdatedAt()
            ))
            .toList();
    }

    private SendInvoiceDispatchResponse executeSingleDispatch(Actor actor,
                                                              UUID invoiceId,
                                                              List<String> requestedChannels,
                                                              String rawCustomMessage,
                                                              boolean confirmPaidResend,
                                                              boolean autoSelectAvailableChannels) {
        IssuanceContext ctx = requireIssuedInvoice(invoiceId, actor);

        HostNotificationSettings settings = hostSettingsRepository.getOrDefault(actor.hostId());
        CustomerActiveChannelRow channelRow = dispatchLogRepository.findCustomerActiveChannels(ctx.getCustomerId()).orElse(null);
        ResolvedChannels resolved = resolveChannels(channelRow, settings);
        if (!resolved.hasAny()) {
            throw InvoiceDispatchException.noContactChannel();
        }

        Instant now = clock.instant();
        Instant lastSentAt = resolveLastSentAt(invoiceId);
        if (computeCooldownRemainingSeconds(lastSentAt, now) > 0L) {
            throw InvoiceDispatchException.rateLimited();
        }

        List<String> selectedChannels = autoSelectAvailableChannels
            ? resolved.availableChannels()
            : validateAndNormalizeSelectedChannels(requestedChannels, resolved);

        InvoiceIssuanceService.Snapshot snapshot = parseSnapshot(ctx.getIssuedSnapshot());
        long total = extractTotal(ctx.getIssuedSnapshot(), snapshot);
        long paidAmount = invoiceRepository.sumConfirmedPayments(invoiceId, actor.hostId());
        long remaining = Math.max(0L, total - paidAmount);
        boolean isPaidFull = remaining == 0L;

        if (isPaidFull && !confirmPaidResend) {
            throw InvoiceDispatchException.paidResendConfirmationRequired();
        }

        String sanitizedMessage = sanitizeCustomMessage(rawCustomMessage);
        String publicPaymentUrl = resolvePublicPaymentUrlIfNeeded(
            invoiceId, resolved.inAppAvailable(), selectedChannels.contains(CHANNEL_EMAIL), isPaidFull
        );

        Map<String, Object> payload = buildDispatchPayload(
            ctx, snapshot, total, paidAmount, remaining, isPaidFull, publicPaymentUrl, now
        );

        InvoiceDispatchLog dispatchLog = InvoiceDispatchLog.create(
            invoiceId,
            actor.hostId(),
            ctx.getCustomerId(),
            actor.accountId(),
            selectedChannels,
            sanitizedMessage,
            isPaidFull,
            payload,
            maxAttempts,
            now
        );
        dispatchLogRepository.save(dispatchLog);

        events.publishEvent(new InvoiceDispatchQueuedEvent(dispatchLog.getId()));

        return new SendInvoiceDispatchResponse(
            dispatchLog.getId(),
            invoiceId,
            selectedChannels,
            dispatchLog.getStatus().name(),
            isPaidFull,
            dispatchLog.getCreatedAt(),
            DISPATCH_ACCEPTED_MESSAGE
        );
    }

    private IssuanceContext requireIssuedInvoice(UUID invoiceId, Actor actor) {
        IssuanceContext ctx = requireScopedInvoice(invoiceId, actor);
        if (!"ISSUED".equals(ctx.getLifecycle())) {
            throw InvoiceDispatchException.notIssued();
        }
        return ctx;
    }

    private IssuanceContext requireScopedInvoice(UUID invoiceId, Actor actor) {
        IssuanceContext ctx = invoiceRepository.findIssuanceContext(invoiceId, actor.hostId()).orElse(null);
        if (ctx != null) {
            return ctx;
        }
        if (invoiceRepository.existsById(invoiceId)) {
            recordSecurityAudit(actor, invoiceId);
            throw InvoiceDispatchException.forbidden();
        }
        throw InvoiceDispatchException.notFound();
    }

    private void recordSecurityAudit(Actor actor, UUID invoiceId) {
        log.warn("SECURITY_AUDIT invoice_send_access_denied actorAccountId={} hostId={} invoiceId={}",
            actor.accountId(), actor.hostId(), invoiceId);
        try {
            requiresNewTx.executeWithoutResult(tx -> invoiceQueryRepository.insertSecurityAudit(
                UUID.randomUUID(),
                actor.accountId(),
                AccountRole.HOST.name(),
                actor.hostId(),
                null,
                "INVOICE",
                invoiceId,
                "INVOICE_SEND_ACCESS_DENIED",
                "Truy cập hoặc gửi hóa đơn ngoài phạm vi quyền hạn bị từ chối (UC51).",
                clock.instant()
            ));
        } catch (RuntimeException ex) {
            log.warn("Failed to persist UC51 security audit log for invoice {}", invoiceId, ex);
        }
    }

    private ResolvedChannels resolveChannels(CustomerActiveChannelRow row, HostNotificationSettings settings) {
        boolean hasAccount = row != null && row.getAccountId() != null;
        boolean accountActive = hasAccount && AccountStatus.ACTIVE.name().equalsIgnoreCase(row.getAccountStatus());
        String inAppDisabledReason = null;
        if (!hasAccount) {
            inAppDisabledReason = "Khách thuê chưa liên kết tài khoản ứng dụng.";
        } else if (!accountActive) {
            inAppDisabledReason = "Tài khoản ứng dụng của khách thuê hiện không ở trạng thái hoạt động.";
        }

        boolean emailSettingOn = settings == null || settings.isEmailEnabled();
        String rawEmail = row != null ? row.getEmail() : null;
        boolean validEmail = isValidEmail(rawEmail);
        boolean emailAvailable = emailSettingOn && validEmail;
        String emailDisabledReason = null;
        if (!emailSettingOn) {
            emailDisabledReason = "Chủ nhà đang tắt tính năng gửi thông báo qua Email trong cài đặt.";
        } else if (!validEmail) {
            emailDisabledReason = "Khách thuê chưa có địa chỉ email hợp lệ.";
        }

        return new ResolvedChannels(
            accountActive,
            inAppDisabledReason,
            emailAvailable,
            emailAvailable ? rawEmail.trim() : null,
            emailDisabledReason
        );
    }

    private List<String> validateAndNormalizeSelectedChannels(List<String> requested, ResolvedChannels resolved) {
        if (requested == null || requested.isEmpty()) {
            throw InvoiceDispatchException.channelRequired();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String item : requested) {
            if (item == null || item.isBlank()) {
                continue;
            }
            String upper = item.trim().toUpperCase(Locale.ROOT);
            if (!CHANNEL_IN_APP.equals(upper) && !CHANNEL_EMAIL.equals(upper)) {
                throw InvoiceDispatchException.channelUnavailable("Kênh gửi không được hỗ trợ: " + item);
            }
            normalized.add(upper);
        }
        if (normalized.isEmpty()) {
            throw InvoiceDispatchException.channelRequired();
        }
        if (normalized.contains(CHANNEL_IN_APP) && !resolved.inAppAvailable()) {
            throw InvoiceDispatchException.channelUnavailable(
                resolved.inAppDisabledReason() != null ? resolved.inAppDisabledReason() : "Kênh Thông báo ứng dụng không khả dụng."
            );
        }
        if (normalized.contains(CHANNEL_EMAIL) && !resolved.emailAvailable()) {
            throw InvoiceDispatchException.channelUnavailable(
                resolved.emailDisabledReason() != null ? resolved.emailDisabledReason() : "Kênh Thư điện tử không khả dụng."
            );
        }
        return new ArrayList<>(normalized);
    }

    private String sanitizeCustomMessage(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if (raw.length() > MAX_CUSTOM_MESSAGE_LENGTH) {
            throw InvoiceDispatchException.invalidCustomMessage("Lời nhắn gửi kèm tối đa " + MAX_CUSTOM_MESSAGE_LENGTH + " ký tự.");
        }
        String cleaned = Jsoup.clean(raw, "", Safelist.none(), PLAIN_TEXT_OUTPUT).trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.length() > MAX_CUSTOM_MESSAGE_LENGTH) {
            cleaned = cleaned.substring(0, MAX_CUSTOM_MESSAGE_LENGTH);
        }
        return cleaned;
    }

    private Instant resolveLastSentAt(UUID invoiceId) {
        Instant dispatchLast = dispatchLogRepository.findLatestCreatedAtByInvoiceId(invoiceId).orElse(null);
        Instant outboxLast = outboxRepository.findLatestCreatedAtByInvoiceId(invoiceId).orElse(null);
        return maxInstant(dispatchLast, outboxLast);
    }

    private Map<UUID, Instant> loadLastSentMap(List<UUID> invoiceIds) {
        Map<UUID, Instant> result = new HashMap<>();
        for (var row : dispatchLogRepository.findLatestCreatedAtByInvoiceIds(invoiceIds)) {
            result.merge(row.getInvoiceId(), row.getLastSentAt(), InvoiceDispatchServiceImpl::maxInstant);
        }
        for (var row : outboxRepository.findLatestCreatedAtByInvoiceIds(invoiceIds)) {
            result.merge(row.getInvoiceId(), row.getLastSentAt(), InvoiceDispatchServiceImpl::maxInstant);
        }
        return result;
    }

    private static Instant maxInstant(Instant a, Instant b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isAfter(b) ? a : b;
    }

    private static long computeCooldownRemainingSeconds(Instant lastSentAt, Instant now) {
        if (lastSentAt == null || now == null) {
            return 0L;
        }
        long elapsed = Duration.between(lastSentAt, now).getSeconds();
        if (elapsed < 0L) {
            return COOLDOWN_SECONDS;
        }
        return Math.max(0L, COOLDOWN_SECONDS - elapsed);
    }

    private String resolvePublicPaymentUrlIfNeeded(UUID invoiceId,
                                                   boolean hasInAppAccount,
                                                   boolean sendingEmail,
                                                   boolean isPaidFull) {
        if (hasInAppAccount || !sendingEmail || isPaidFull || publicPaymentLinkService == null) {
            return null;
        }
        try {
            var created = publicPaymentLinkService.createLink(invoiceId);
            if (created != null && created.token() != null && !created.token().isBlank()) {
                String origin = authProperties != null && authProperties.frontendOrigin() != null
                    ? authProperties.frontendOrigin().replaceAll("/+$", "")
                    : "";
                return origin + "/pay/" + created.token();
            }
        } catch (RuntimeException ex) {
            log.warn("Could not generate public payment link for email-only dispatch of invoice {}: {}",
                invoiceId, ex.getMessage());
        }
        return null;
    }

    private Map<String, Object> buildDispatchPayload(IssuanceContext ctx,
                                                     InvoiceIssuanceService.Snapshot snapshot,
                                                     long total,
                                                     long paidAmount,
                                                     long remaining,
                                                     boolean isPaidFull,
                                                     String publicPaymentUrl,
                                                     Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("invoiceId", ctx.getInvoiceId());
        payload.put("invoiceNumber", ctx.getInvoiceNumber());
        payload.put("paymentReference", ctx.getPaymentReference());
        payload.put("total", total);
        payload.put("paidAmount", paidAmount);
        payload.put("remaining", remaining);
        payload.put("paidResend", isPaidFull);
        payload.put("dueDate", ctx.getDueDate() != null ? ctx.getDueDate().toString() : null);
        LocalDate periodFrom = ctx.getFromDate() != null ? ctx.getFromDate() : ctx.getCycleStart();
        LocalDate periodTo = ctx.getToDate() != null ? ctx.getToDate() : ctx.getCycleEnd();
        payload.put("billingPeriodFrom", periodFrom != null ? periodFrom.toString() : null);
        payload.put("billingPeriodTo", periodTo != null ? periodTo.toString() : null);
        payload.put("roomCode", ctx.getRoomCode());
        payload.put("buildingName", ctx.getBuildingName());
        payload.put("issuedAt", (ctx.getIssuedAt() != null ? ctx.getIssuedAt() : now).toString());
        if (publicPaymentUrl != null) {
            payload.put("publicPaymentUrl", publicPaymentUrl);
        }
        if (snapshot != null && snapshot.lines() != null) {
            List<Map<String, Object>> lines = new ArrayList<>(snapshot.lines().size());
            for (var line : snapshot.lines()) {
                Map<String, Object> lineMap = new LinkedHashMap<>();
                lineMap.put("name", line.name());
                lineMap.put("quantity", line.quantity());
                lineMap.put("unitPrice", line.unitPrice());
                lineMap.put("amount", line.amount());
                lines.add(lineMap);
            }
            payload.put("lines", lines);
        }
        return payload;
    }

    private InvoiceIssuanceService.Snapshot parseSnapshot(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return json.readValue(raw, InvoiceIssuanceService.Snapshot.class);
        } catch (RuntimeException ex) {
            log.warn("Failed to parse issued_snapshot JSON in UC51", ex);
            return null;
        }
    }

    private long extractTotal(String rawSnapshot, InvoiceIssuanceService.Snapshot parsed) {
        if (parsed != null) {
            return parsed.total();
        }
        if (rawSnapshot == null || rawSnapshot.isBlank()) {
            return 0L;
        }
        try {
            var root = json.readTree(rawSnapshot);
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

    private static List<UUID> deduplicateIds(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<UUID> unique = new LinkedHashSet<>();
        for (UUID id : ids) {
            if (id != null) {
                unique.add(id);
                if (unique.size() >= MAX_BATCH_SIZE) {
                    break;
                }
            }
        }
        return new ArrayList<>(unique);
    }

    private static boolean isValidEmail(String email) {
        return email != null && !email.isBlank() && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private record ResolvedChannels(
        boolean inAppAvailable,
        String inAppDisabledReason,
        boolean emailAvailable,
        String emailAddress,
        String emailDisabledReason
    ) {
        boolean hasAny() {
            return inAppAvailable || emailAvailable;
        }

        List<String> availableChannels() {
            List<String> list = new ArrayList<>(2);
            if (inAppAvailable) list.add(CHANNEL_IN_APP);
            if (emailAvailable) list.add(CHANNEL_EMAIL);
            return list;
        }
    }
}
