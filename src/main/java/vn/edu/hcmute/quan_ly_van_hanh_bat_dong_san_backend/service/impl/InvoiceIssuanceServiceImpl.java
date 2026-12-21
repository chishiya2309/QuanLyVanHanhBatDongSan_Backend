package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.InvoiceIssuanceFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceIssuanceRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomPaymentPolicy;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.SupportedBank;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingPolicyRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceIssuanceRequestRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceNotificationOutboxRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.IssuanceContext;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.SupportedBankRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.InvoiceIssuedNotificationEvent;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class InvoiceIssuanceServiceImpl implements InvoiceIssuanceService {
    private static final int MAX_COLLISION_RETRIES = 3;
    private static final int MAX_BATCH_SIZE = 100;
    private static final int MAX_OUTBOX_ATTEMPTS = 5;
    private static final String IMMUTABILITY_NOTICE = "Sau khi phát hành, các dòng chi phí, số hiệu và dữ liệu tài chính của hóa đơn sẽ bị khóa bất biến và kỳ tính tiền sẽ được niêm phong.";

    private final InvoiceRepository invoiceRepository;
    private final InvoiceIssuanceRequestRepository requestRepository;
    private final InvoiceNotificationOutboxRepository outboxRepository;
    private final HostNotificationSettingsRepository hostNotificationSettingsRepository;
    private final FundingPolicyRepository policyRepository;
    private final FundingSourceRepository fundingSourceRepository;
    private final SupportedBankRepository supportedBankRepository;
    private final ProvisionalAccess access;
    private final InvoiceDraftService drafts;
    private final ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final Clock clock;
    private final TransactionTemplate requiresNewTx;

    public InvoiceIssuanceServiceImpl(InvoiceRepository invoiceRepository,
            InvoiceIssuanceRequestRepository requestRepository,
            InvoiceNotificationOutboxRepository outboxRepository,
            FundingPolicyRepository policyRepository,
            FundingSourceRepository fundingSourceRepository,
            SupportedBankRepository supportedBankRepository,
            ProvisionalAccess access,
            InvoiceDraftService drafts,
            ApplicationEventPublisher events,
            ObjectMapper json,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this(invoiceRepository, requestRepository, outboxRepository, null, policyRepository,
                fundingSourceRepository, supportedBankRepository, access, drafts, events, json, clock,
                transactionManager);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public InvoiceIssuanceServiceImpl(InvoiceRepository invoiceRepository,
            InvoiceIssuanceRequestRepository requestRepository,
            InvoiceNotificationOutboxRepository outboxRepository,
            HostNotificationSettingsRepository hostNotificationSettingsRepository,
            FundingPolicyRepository policyRepository,
            FundingSourceRepository fundingSourceRepository,
            SupportedBankRepository supportedBankRepository,
            ProvisionalAccess access,
            InvoiceDraftService drafts,
            ApplicationEventPublisher events,
            ObjectMapper json,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.invoiceRepository = invoiceRepository;
        this.requestRepository = requestRepository;
        this.outboxRepository = outboxRepository;
        this.hostNotificationSettingsRepository = hostNotificationSettingsRepository;
        this.policyRepository = policyRepository;
        this.fundingSourceRepository = fundingSourceRepository;
        this.supportedBankRepository = supportedBankRepository;
        this.access = access;
        this.drafts = drafts;
        this.events = events;
        this.json = json;
        this.clock = clock;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public UUID draft(UUID periodId) {
        return drafts.create(periodId, null, false).invoiceId();
    }

    @Override
    public void issue(UUID invoiceId, LocalDate dueDate, boolean confirmPastDue) {
        issue(invoiceId, new IssueCommand(dueDate, confirmPastDue, null, null, null, null, null, null));
    }

    @Override
    @Transactional(readOnly = true)
    public IssuanceReview getIssuanceReview(UUID invoiceId) {
        var actor = access.require(AccountRole.HOST);
        var ctx = loadAccessibleContext(invoiceId, actor);
        validateRelationalContext(ctx, actor.hostId());

        if ("ISSUED".equals(ctx.getLifecycle())) {
            throw conflict("INVOICE_ALREADY_ISSUED", "Hóa đơn đã được phát hành chính thức.");
        }
        if (!"DRAFT".equals(ctx.getLifecycle())) {
            throw conflict("INVOICE_INVALID_LIFECYCLE", "Hóa đơn không ở trạng thái bản nháp hợp lệ để phát hành.");
        }

        var draftReview = drafts.review(invoiceId);
        var calculation = draftReview.calculation();
        var evaluation = evaluateDraftReadiness(ctx, draftReview);

        Long total = evaluation.validCalculation() ? calculation.total() : null;
        long paidAmount = invoiceRepository.sumConfirmedPayments(invoiceId, actor.hostId());
        Long expectedRemaining = total == null ? null : Math.max(0L, total - paidAmount);

        LocalDate due = ctx.getDueDate();
        boolean pastDue = due != null && due.isBefore(access.today());
        boolean hasPastDueReason = ctx.getPastDueReason() != null && !ctx.getPastDueReason().isBlank();
        boolean pastDueConfirmed = Boolean.TRUE.equals(ctx.getDraftPastDueConfirmed()) && hasPastDueReason;

        var warnings = new ArrayList<Warning>();
        if (due == null) {
            // Blocking handled in evaluation if due date missing
        } else if (pastDue && !pastDueConfirmed) {
            warnings.add(new Warning("PAST_DUE_DATE",
                    "Ngày đến hạn thanh toán đã qua. Hóa đơn có thể được ghi nhận quá hạn ngay sau khi phát hành.",
                    true));
        }

        PaymentResolution payment = resolvePaymentForReview(ctx, total);
        if (payment.transferUnavailable()) {
            warnings.add(new Warning("TRANSFER_UNAVAILABLE",
                    "Phương thức chuyển khoản của phòng hiện chưa khả dụng. Bạn có thể cập nhật tài khoản nhận tiền hoặc xác nhận phát hành chỉ với tiền mặt.",
                    true));
        }

        String blockingMessage = evaluation.blockingMessage();
        if (blockingMessage == null && due == null) {
            blockingMessage = "Ngày đến hạn thanh toán chưa được xác định. Hãy bổ sung tại UC48.";
        } else if (blockingMessage == null && payment.blockingMessage() != null) {
            blockingMessage = payment.blockingMessage();
        }

        boolean canIssue = blockingMessage == null;
        boolean requiresConfirmation = canIssue && ((pastDue && !pastDueConfirmed) || payment.transferUnavailable());

        var totals = summarizeLineAmounts(calculation);
        var availableChannels = resolveAvailableChannels(ctx);
        String projectedNumber = ctx.getInvoiceNumber() != null ? ctx.getInvoiceNumber()
                : formatInvoiceNumber(invoiceId);

        return new IssuanceReview(
                invoiceId,
                ctx.getLifecycle(),
                projectedNumber,
                ctx.getInvoiceVersion(),
                calculation != null ? calculation.sourceFingerprint() : null,
                canIssue,
                requiresConfirmation,
                blockingMessage,
                new HostSummary(ctx.getHostId(), ctx.getHostBusinessName(), ctx.getHostBusinessEmail(),
                        ctx.getHostBusinessPhone()),
                new BuildingSummary(ctx.getBuildingId(), ctx.getBuildingName(), ctx.getBuildingAddress()),
                new RoomSummary(ctx.getRoomId(), ctx.getRoomCode(), ctx.getRoomName()),
                new ContractSummary(ctx.getContractId(), ctx.getContractNumber(), ctx.getRentalStatus(),
                        ctx.getContractStartDate(), ctx.getContractEndDate(), ctx.getPaymentTermDays()),
                new CustomerSummary(ctx.getCustomerId(), ctx.getCustomerFullName(), ctx.getCustomerPhone(),
                        ctx.getCustomerEmail()),
                new PeriodSummary(ctx.getPeriodId(), ctx.getTenancyId(), ctx.getFromDate(), ctx.getToDate(),
                        ctx.getCycleStart(), ctx.getCycleEnd(), ctx.getPeriodStatus()),
                calculation != null ? calculation.lines() : List.of(),
                calculation != null ? calculation.issues() : List.of(),
                totals.subtotalBeforeDiscounts(),
                totals.surchargeTotal(),
                totals.discountTotal(),
                totals.rentWaived(),
                total,
                paidAmount,
                expectedRemaining,
                due,
                pastDue,
                pastDueConfirmed,
                payment.instructions(),
                payment.transferUnavailable(),
                payment.canConfirmCashOnly(),
                List.copyOf(warnings),
                true,
                availableChannels,
                IMMUTABILITY_NOTICE);
    }

    @Override
    @Transactional(readOnly = true)
    public IssuanceResult getIssuanceStatus(UUID invoiceId) {
        var actor = access.require(AccountRole.HOST);
        var ctx = loadAccessibleContext(invoiceId, actor);
        validateRelationalContext(ctx, actor.hostId());

        if (!"ISSUED".equals(ctx.getLifecycle())) {
            throw conflict("INVOICE_NOT_ISSUED", "Hóa đơn hiện vẫn ở trạng thái bản nháp và chưa được phát hành.");
        }
        return buildResultFromIssuedContext(ctx, actor.hostId(), true, false,
                "Hóa đơn đã được phát hành chính thức.");
    }

    @Override
    public IssuanceResult issue(UUID invoiceId, IssueCommand command) {
        return issueWithKeyOutcome(invoiceId, command).result();
    }

    private KeyExecution issueWithKeyOutcome(UUID invoiceId, IssueCommand command) {
        var actor = access.require(AccountRole.HOST);
        IssueCommand effective = command == null
                ? new IssueCommand(null, false, null, null, null, null, null, null)
                : command;

        if (effective.idempotencyKey() != null && effective.idempotencyKey().isBlank()) {
            throw bad("INVOICE_INVALID_IDEMPOTENCY_KEY", "Idempotency-Key không được để trống.");
        }
        if (effective.idempotencyKey() != null && effective.idempotencyKey().length() > 128) {
            throw bad("INVOICE_INVALID_IDEMPOTENCY_KEY", "Idempotency-Key tối đa 128 ký tự.");
        }
        if (effective.pastDueReason() != null && effective.pastDueReason().length() > 500) {
            throw bad("INVOICE_INVALID_PAST_DUE_REASON", "Lý do xác nhận quá hạn tối đa 500 ký tự.");
        }

        int attempt = 0;
        while (true) {
            final int currentAttempt = attempt;
            try {
                return requiresNewTx
                        .execute(txStatus -> executeSingleIssuance(invoiceId, effective, actor, currentAttempt));
            } catch (DataIntegrityViolationException ex) {
                if (isIdentifierUniqueViolation(ex) && attempt < MAX_COLLISION_RETRIES) {
                    attempt++;
                    log.warn("Identifier collision while issuing invoice {}, retrying attempt {}", invoiceId, attempt);
                    continue;
                }
                if (isIdentifierUniqueViolation(ex)) {
                    throw conflict("INVOICE_IDENTIFIER_CONFLICT",
                            "Không thể xác lập số hiệu hoặc mã nhận diện thanh toán duy nhất. Vui lòng thử lại.");
                }
                throw ex;
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public BatchIssuanceReview previewBatchIssue(List<UUID> invoiceIds) {
        var actor = access.require(AccountRole.HOST);
        if (invoiceIds == null || invoiceIds.isEmpty() || invoiceIds.size() > MAX_BATCH_SIZE) {
            throw bad("INVOICE_BATCH_INVALID_SIZE", "Danh sách phát hành hàng loạt phải từ 1 đến 100 hóa đơn.");
        }

        var uniqueIds = new LinkedHashSet<>(invoiceIds);
        var contexts = invoiceRepository.findIssuanceContexts(uniqueIds, actor.hostId()).stream()
                .collect(Collectors.toMap(IssuanceContext::getInvoiceId, Function.identity()));

        var counts = new EnumMap<BatchCategory, Long>(BatchCategory.class);
        for (var cat : BatchCategory.values())
            counts.put(cat, 0L);

        var items = new ArrayList<BatchIssuancePreviewItem>(uniqueIds.size());
        long totalEligibleAmount = 0L;
        long totalExpectedRemaining = 0L;

        for (UUID id : uniqueIds) {
            var ctx = contexts.get(id);
            if (ctx == null) {
                var scope = invoiceRepository.findScopeView(id).orElse(null);
                String msg = (scope != null && scope.getHostId() != null && !actor.hostId().equals(scope.getHostId()))
                        ? "Bạn không có quyền truy cập hóa đơn này."
                        : "Hóa đơn không tồn tại hoặc dữ liệu liên kết không hợp lệ.";
                counts.merge(BatchCategory.INELIGIBLE, 1L, Long::sum);
                items.add(new BatchIssuancePreviewItem(id, null, null, null, null, null, null, null, null,
                        null, 0L, null, BatchCategory.INELIGIBLE, false, false, false, null, null, msg, List.of(),
                        List.of()));
                continue;
            }

            if ("ISSUED".equals(ctx.getLifecycle())) {
                Snapshot snap = readSnapshotSafe(ctx.getIssuedSnapshot());
                Long total = snap != null ? snap.total() : null;
                long paid = invoiceRepository.sumConfirmedPayments(id, actor.hostId());
                Long remaining = total == null ? null : Math.max(0L, total - paid);
                counts.merge(BatchCategory.ALREADY_ISSUED, 1L, Long::sum);
                items.add(new BatchIssuancePreviewItem(id, ctx.getPeriodId(), ctx.getInvoiceNumber(), ctx.getRoomCode(),
                        ctx.getBuildingName(), ctx.getCustomerFullName(), ctx.getFromDate(), ctx.getToDate(),
                        ctx.getDueDate(),
                        total, paid, remaining, BatchCategory.ALREADY_ISSUED, false, false, false,
                        ctx.getInvoiceVersion(), null, "Hóa đơn đã được phát hành trước đó.", List.of(), List.of()));
                continue;
            }

            if (!"DRAFT".equals(ctx.getLifecycle()) || !isRelationalValid(ctx, actor.hostId())) {
                counts.merge(BatchCategory.INELIGIBLE, 1L, Long::sum);
                items.add(new BatchIssuancePreviewItem(id, ctx.getPeriodId(), ctx.getInvoiceNumber(), ctx.getRoomCode(),
                        ctx.getBuildingName(), ctx.getCustomerFullName(), ctx.getFromDate(), ctx.getToDate(),
                        ctx.getDueDate(),
                        null, 0L, null, BatchCategory.INELIGIBLE, false, false, false,
                        ctx.getInvoiceVersion(), null, "Hóa đơn hoặc liên kết hợp đồng/kỳ không hợp lệ.", List.of(),
                        List.of()));
                continue;
            }

            var review = drafts.review(id);
            var calc = review.calculation();
            var readiness = evaluateDraftReadiness(ctx, review);
            Long total = readiness.validCalculation() ? calc.total() : null;
            long paid = invoiceRepository.sumConfirmedPayments(id, actor.hostId());
            Long remaining = total == null ? null : Math.max(0L, total - paid);
            LocalDate due = ctx.getDueDate();
            boolean pastDue = due != null && due.isBefore(access.today())
                    && !Boolean.TRUE.equals(ctx.getDraftPastDueConfirmed());
            PaymentResolution payment = resolvePaymentForReview(ctx, total);

            var warnings = new ArrayList<Warning>();
            if (pastDue) {
                warnings.add(new Warning("PAST_DUE_DATE", "Ngày đến hạn đã qua, cần xác nhận riêng.", true));
            }
            if (payment.transferUnavailable()) {
                warnings.add(new Warning("TRANSFER_UNAVAILABLE", "Chuyển khoản không khả dụng, cần xác nhận tiền mặt.",
                        true));
            }

            String blocker = readiness.blockingMessage();
            if (blocker == null && due == null)
                blocker = "Chưa có ngày đến hạn thanh toán.";
            if (blocker == null && payment.blockingMessage() != null)
                blocker = payment.blockingMessage();

            BatchCategory category;
            String message;
            if (blocker != null) {
                category = BatchCategory.INELIGIBLE;
                message = blocker;
            } else if (!warnings.isEmpty()) {
                category = BatchCategory.NEEDS_CONFIRMATION;
                message = warnings.stream().map(Warning::message).collect(Collectors.joining(" "));
            } else {
                category = BatchCategory.ELIGIBLE;
                message = "Đủ điều kiện phát hành.";
                totalEligibleAmount += total;
                totalExpectedRemaining += remaining;
            }

            counts.merge(category, 1L, Long::sum);
            items.add(new BatchIssuancePreviewItem(id, ctx.getPeriodId(),
                    ctx.getInvoiceNumber() != null ? ctx.getInvoiceNumber() : formatInvoiceNumber(id),
                    ctx.getRoomCode(), ctx.getBuildingName(), ctx.getCustomerFullName(),
                    ctx.getFromDate(), ctx.getToDate(), due, total, paid, remaining,
                    category, pastDue, payment.transferUnavailable(), payment.canConfirmCashOnly(),
                    ctx.getInvoiceVersion(), calc != null ? calc.sourceFingerprint() : null,
                    message, List.copyOf(warnings), calc != null ? calc.issues() : List.of()));
        }

        return new BatchIssuanceReview(uniqueIds.size(), Collections.unmodifiableMap(counts),
                totalEligibleAmount, totalExpectedRemaining, true, List.copyOf(items));
    }

    @Override
    public BatchIssuanceResult issueBatch(BatchIssueCommand command) {
        access.require(AccountRole.HOST);
        if (command == null || command.invoiceIds() == null || command.invoiceIds().isEmpty()
                || command.invoiceIds().size() > MAX_BATCH_SIZE) {
            throw bad("INVOICE_BATCH_INVALID_SIZE", "Danh sách phát hành hàng loạt phải từ 1 đến 100 hóa đơn.");
        }

        var itemOverrides = new HashMap<UUID, BatchIssueItemCommand>();
        if (command.items() != null) {
            for (var item : command.items()) {
                if (item != null && item.invoiceId() != null) {
                    itemOverrides.putIfAbsent(item.invoiceId(), item);
                }
            }
        }

        var counts = new EnumMap<BatchItemOutcome, Long>(BatchItemOutcome.class);
        for (var outcome : BatchItemOutcome.values())
            counts.put(outcome, 0L);

        var results = new ArrayList<BatchIssuanceItemResult>(command.invoiceIds().size());
        var seen = new HashSet<UUID>();
        long totalIssuedAmount = 0L;

        for (UUID invoiceId : command.invoiceIds()) {
            if (!seen.add(invoiceId)) {
                counts.merge(BatchItemOutcome.SKIPPED, 1L, Long::sum);
                results.add(new BatchIssuanceItemResult(invoiceId, null, null, null,
                        BatchItemOutcome.SKIPPED, null, null, null, null,
                        "DUPLICATE_IN_BATCH", "Hóa đơn bị trùng lặp trong cùng lô phát hành."));
                continue;
            }

            var ov = itemOverrides.get(invoiceId);
            String perItemIdempotencyKey = (command.idempotencyKey() == null || command.idempotencyKey().isBlank())
                    ? null
                    : "BATCH:" + sha256Hex(command.idempotencyKey().strip() + ":" + invoiceId);

            var singleCmd = new IssueCommand(
                    ov != null ? ov.dueDate() : null,
                    ov != null && ov.confirmPastDue() != null ? ov.confirmPastDue() : command.confirmPastDue(),
                    ov != null ? ov.version() : null,
                    ov != null ? ov.sourceFingerprint() : null,
                    ov != null && ov.pastDueReason() != null ? ov.pastDueReason() : command.pastDueReason(),
                    command.sendNotification(),
                    ov != null && ov.confirmedPaymentMode() != null ? ov.confirmedPaymentMode()
                            : command.confirmedPaymentMode(),
                    perItemIdempotencyKey);

            try {
                var execution = issueWithKeyOutcome(invoiceId, singleCmd);
                var issued = execution.result();
                BatchItemOutcome outcome = execution.alreadyIssuedBeforeKey()
                        ? BatchItemOutcome.ALREADY_ISSUED
                        : BatchItemOutcome.ISSUED;
                if (outcome == BatchItemOutcome.ISSUED) {
                    totalIssuedAmount += issued.total();
                }
                counts.merge(outcome, 1L, Long::sum);
                results.add(new BatchIssuanceItemResult(
                        issued.invoiceId(),
                        issued.periodId(),
                        issued.invoiceNumber(),
                        issued.paymentReference(),
                        outcome,
                        issued.total(),
                        issued.remaining(),
                        issued.paymentStatus(),
                        issued.notificationStatus(),
                        null,
                        issued.message()));
            } catch (InvoiceIssuanceFailure ex) {
                counts.merge(BatchItemOutcome.FAILED, 1L, Long::sum);
                results.add(new BatchIssuanceItemResult(invoiceId, null, null, null,
                        BatchItemOutcome.FAILED, null, null, null, null, ex.getCode(), ex.getReason()));
            } catch (RuntimeException ex) {
                log.error("Batch issuance unexpected failure for invoice {}", invoiceId, ex);
                counts.merge(BatchItemOutcome.FAILED, 1L, Long::sum);
                results.add(new BatchIssuanceItemResult(invoiceId, null, null, null,
                        BatchItemOutcome.FAILED, null, null, null, null,
                        "INVOICE_BATCH_ITEM_ERROR", "Không thể phát hành hóa đơn do lỗi hệ thống."));
            }
        }

        return new BatchIssuanceResult(command.invoiceIds().size(), Collections.unmodifiableMap(counts),
                totalIssuedAmount, List.copyOf(results));
    }

    private KeyExecution executeSingleIssuance(UUID invoiceId, IssueCommand command, Actor actor,
            int collisionAttempt) {
        String idempotencyKey = command.idempotencyKey() == null ? null : command.idempotencyKey().strip();
        String requestHash = idempotencyKey == null ? null : computeRequestHash(invoiceId, command);

        if (idempotencyKey != null) {
            int reserved = requestRepository.reserve(actor.hostId(), idempotencyKey, invoiceId, requestHash,
                    clock.instant());
            if (reserved == 0) {
                var existing = requestRepository.lockByKey(actor.hostId(), idempotencyKey)
                        .orElseThrow(() -> conflict("INVOICE_IDEMPOTENCY_CONFLICT",
                                "Không thể xác minh trạng thái yêu cầu phát hành."));
                if (!existing.getInvoiceId().equals(invoiceId) || !existing.getRequestHash().equals(requestHash)) {
                    throw conflict("INVOICE_IDEMPOTENCY_CONFLICT",
                            "Idempotency-Key đã được sử dụng cho một yêu cầu phát hành khác.");
                }
                if (existing.getStatus() == InvoiceIssuanceRequest.Status.COMPLETED
                        && existing.getResponsePayload() != null) {
                    var replayed = json.readValue(existing.getResponsePayload(), IssuanceResult.class);
                    var replayResult = new IssuanceResult(
                            replayed.invoiceId(), replayed.periodId(), replayed.invoiceNumber(),
                            replayed.paymentReference(), replayed.lifecycle(), replayed.version(),
                            replayed.issuedAt(), replayed.issuedBy(), replayed.dueDate(),
                            replayed.total(), replayed.paidAmount(), replayed.remaining(),
                            replayed.paymentStatus(), replayed.pastDueConfirmed(), replayed.pastDueReason(),
                            replayed.confirmedPaymentMode(), true, true,
                            replayed.notificationRequested(), replayed.notificationStatus(),
                            replayed.notificationOutboxId(),
                            "Hóa đơn đã được phát hành từ yêu cầu này trước đó.");
                    return new KeyExecution(replayResult, replayed.alreadyIssued());
                }
            }
        }

        var initialCtx = loadAccessibleContext(invoiceId, actor);
        validateRelationalContext(initialCtx, actor.hostId());

        // Lock room before period and invoice to match Meter/PaymentPolicy lock
        // ordering and prevent deadlocks.
        invoiceRepository.lockRoomForIssuance(initialCtx.getRoomId(), actor.hostId())
                .orElseThrow(() -> inaccessible(invoiceId, actor));
        invoiceRepository.lockPeriodForIssuance(initialCtx.getPeriodId(), actor.hostId())
                .orElseThrow(() -> inaccessible(invoiceId, actor));

        var ctx = invoiceRepository.findIssuanceContext(invoiceId, actor.hostId())
                .orElseThrow(() -> inaccessible(invoiceId, actor));

        if ("ISSUED".equals(ctx.getLifecycle())) {
            var existingResult = buildResultFromIssuedContext(ctx, actor.hostId(), true, false,
                    "Hóa đơn đã được phát hành trước đó bởi một yêu cầu khác.");
            if (idempotencyKey != null) {
                requestRepository.markCompleted(actor.hostId(), idempotencyKey, json.writeValueAsString(existingResult),
                        clock.instant());
            }
            return new KeyExecution(existingResult, true);
        }
        if (!"DRAFT".equals(ctx.getLifecycle())) {
            throw conflict("INVOICE_INVALID_LIFECYCLE", "Hóa đơn không ở trạng thái bản nháp hợp lệ để phát hành.");
        }
        if (!"OPEN".equals(ctx.getPeriodStatus())
                || invoiceRepository.existsOtherIssuedInvoiceInPeriod(ctx.getPeriodId(), invoiceId)) {
            throw conflict("INVOICE_PERIOD_SEALED",
                    "Kỳ tính tiền đã được niêm phong hoặc đã có hóa đơn chính thức khác.");
        }

        if (command.version() != null && !command.version().equals(ctx.getInvoiceVersion())) {
            throw conflict("INVOICE_CONCURRENCY_CONFLICT",
                    "Nội dung hóa đơn đã thay đổi kể từ lúc rà soát. Vui lòng tải lại thông tin mới nhất.");
        }

        var review = drafts.review(invoiceId);
        if (command.sourceFingerprint() != null) {
            String currentFp = review.calculation() != null ? review.calculation().sourceFingerprint() : null;
            if (!command.sourceFingerprint().equals(currentFp) || review.stale()) {
                throw conflict("INVOICE_STALE_SOURCE",
                        "Dữ liệu nguồn đã thay đổi sau khi rà soát. Vui lòng quay lại UC48 để tính toán lại.");
            }
        }

        var readiness = evaluateDraftReadiness(ctx, review);
        if (!readiness.validCalculation()) {
            throw conflict(readiness.errorCode(), readiness.blockingMessage());
        }

        var calculation = review.calculation();
        long total = calculation.total();

        LocalDate due = command.dueDate() != null ? command.dueDate() : ctx.getDueDate();
        if (due == null || due.getYear() < 1 || due.getYear() > 9999) {
            throw bad("INVOICE_INVALID_DUE_DATE", "Ngày đến hạn thanh toán chưa được xác định hoặc không hợp lệ.");
        }

        boolean isPastDue = due.isBefore(access.today());
        boolean acknowledged = command.confirmPastDue()
                || (due.equals(ctx.getDueDate()) && Boolean.TRUE.equals(ctx.getDraftPastDueConfirmed()));
        if (isPastDue && !acknowledged) {
            throw bad("INVOICE_PAST_DUE_CONFIRMATION_REQUIRED",
                    "Ngày đến hạn đã qua. Hãy xác nhận phát hành quá hạn hoặc cập nhật ngày đến hạn.");
        }
        String pastDueReason = null;
        if (isPastDue) {
            if (command.pastDueReason() != null && !command.pastDueReason().isBlank()) {
                pastDueReason = command.pastDueReason().strip();
            } else if (ctx.getPastDueReason() != null && !ctx.getPastDueReason().isBlank()) {
                pastDueReason = ctx.getPastDueReason().strip();
            } else if (command.version() != null) {
                throw bad("INVOICE_PAST_DUE_REASON_REQUIRED",
                        "Vui lòng nhập lý do khi xác nhận phát hành hóa đơn có ngày đến hạn đã qua.");
            }
        }

        PaymentExecution payment = resolveAndLockPaymentForIssuance(ctx, actor.hostId(), total,
                command.confirmedPaymentMode());

        // Re-verify UC49 freshness right before sealing to guarantee source consistency
        // within the lock.
        var latestReview = drafts.review(invoiceId);
        if (latestReview.requiresRecalculation()) {
            throw conflict("INVOICE_STALE_SOURCE",
                    "Dữ liệu nguồn đã thay đổi. Hãy tính lại hóa đơn trước khi phát hành.");
        }

        String invoiceNumber = determineInvoiceNumber(ctx, invoiceId, collisionAttempt);
        String paymentReference = determinePaymentReference(ctx, invoiceId, collisionAttempt);
        Instant issuedAt = clock.instant();
        var totals = summarizeLineAmounts(calculation);

        var snapshot = new Snapshot(
                total,
                calculation.lines().stream().map(InvoiceDraftService.Line::value).toList(),
                payment.instructions(),
                payment.bankBin(),
                ctx.getRoomCode(),
                ctx.getBuildingName(),
                invoiceId,
                invoiceNumber,
                issuedAt,
                actor.accountId(),
                due,
                totals.subtotalBeforeDiscounts(),
                totals.surchargeTotal(),
                totals.discountTotal(),
                totals.rentWaived(),
                new HostSummary(ctx.getHostId(), ctx.getHostBusinessName(), ctx.getHostBusinessEmail(),
                        ctx.getHostBusinessPhone()),
                new CustomerSummary(ctx.getCustomerId(), ctx.getCustomerFullName(), ctx.getCustomerPhone(),
                        ctx.getCustomerEmail()),
                new BuildingSummary(ctx.getBuildingId(), ctx.getBuildingName(), ctx.getBuildingAddress()),
                new RoomSummary(ctx.getRoomId(), ctx.getRoomCode(), ctx.getRoomName()),
                new ContractSummary(ctx.getContractId(), ctx.getContractNumber(), ctx.getRentalStatus(),
                        ctx.getContractStartDate(), ctx.getContractEndDate(), ctx.getPaymentTermDays()),
                new PeriodSummary(ctx.getPeriodId(), ctx.getTenancyId(), ctx.getFromDate(), ctx.getToDate(),
                        ctx.getCycleStart(), ctx.getCycleEnd(), "SEALED"),
                new CalculationMeta(calculation.status().name(), calculation.sourceFingerprint(),
                        calculation.sourceVersions(), totals.rentWaived()),
                payment.mode().name(),
                isPastDue && acknowledged,
                pastDueReason);

        String snapshotJson = json.writeValueAsString(snapshot);
        int issuedRows = invoiceRepository.issueInvoiceWithMetadata(
                invoiceId,
                invoiceNumber,
                due,
                paymentReference,
                snapshotJson,
                issuedAt,
                actor.accountId(),
                pastDueReason,
                payment.mode().name());
        if (issuedRows != 1) {
            throw conflict("INVOICE_CONCURRENCY_CONFLICT", "Hóa đơn không thể phát hành do đã thay đổi đồng thời.");
        }

        int sealedRows = invoiceRepository.sealOpenPeriod(ctx.getPeriodId());
        if (sealedRows != 1) {
            throw conflict("INVOICE_PERIOD_SEALED", "Kỳ tính tiền không còn ở trạng thái mở để niêm phong.");
        }

        long paidAmount = invoiceRepository.sumConfirmedPayments(invoiceId, actor.hostId());
        long remaining = Math.max(0L, total - paidAmount);
        InvoicePaymentStatus paymentStatus = computePaymentStatus(total, paidAmount, remaining);

        var previousAudit = new LinkedHashMap<String, Object>();
        previousAudit.put("lifecycle", ctx.getLifecycle());
        previousAudit.put("version", ctx.getInvoiceVersion());
        previousAudit.put("dueDate", ctx.getDueDate());
        previousAudit.put("periodStatus", ctx.getPeriodStatus());

        var nextAudit = new LinkedHashMap<String, Object>();
        nextAudit.put("lifecycle", "ISSUED");
        nextAudit.put("version", ctx.getInvoiceVersion() + 1);
        nextAudit.put("invoiceNumber", invoiceNumber);
        nextAudit.put("paymentReference", paymentReference);
        nextAudit.put("issuedAt", issuedAt);
        nextAudit.put("issuedBy", actor.accountId());
        nextAudit.put("dueDate", due);
        nextAudit.put("total", total);
        nextAudit.put("paidAmount", paidAmount);
        nextAudit.put("remaining", remaining);
        nextAudit.put("paymentStatus", paymentStatus.name());
        nextAudit.put("pastDueConfirmed", isPastDue && acknowledged);
        nextAudit.put("pastDueReason", pastDueReason);
        nextAudit.put("confirmedPaymentMode", payment.mode().name());
        nextAudit.put("sourceFingerprint", calculation.sourceFingerprint());

        invoiceRepository.auditDraft(
                invoiceId,
                ctx.getPeriodId(),
                actor.accountId(),
                "ISSUE",
                json.writeValueAsString(previousAudit),
                json.writeValueAsString(nextAudit));

        boolean sendNotification = command.sendNotification() != null
                ? Boolean.TRUE.equals(command.sendNotification())
                : (hostNotificationSettingsRepository == null
                        || hostNotificationSettingsRepository.getOrDefault(actor.hostId())
                                .isNewInvoiceNotificationEnabled());
        UUID outboxId = null;
        String notificationStatus = "NOT_REQUESTED";

        if (sendNotification) {
            var outboxPayload = new LinkedHashMap<String, Object>();
            outboxPayload.put("invoiceId", invoiceId);
            outboxPayload.put("invoiceNumber", invoiceNumber);
            outboxPayload.put("paymentReference", paymentReference);
            outboxPayload.put("total", total);
            outboxPayload.put("paidAmount", paidAmount);
            outboxPayload.put("remaining", remaining);
            outboxPayload.put("paymentStatus", paymentStatus.name());
            outboxPayload.put("dueDate", due);
            outboxPayload.put("roomCode", ctx.getRoomCode());
            outboxPayload.put("buildingName", ctx.getBuildingName());
            outboxPayload.put("issuedAt", issuedAt);
            outboxPayload.put("zeroAmount", total == 0);

            UUID candidateOutboxId = UUID.randomUUID();
            outboxRepository.enqueueIfAbsent(
                    candidateOutboxId,
                    "NEW_INVOICE:" + invoiceId,
                    invoiceId,
                    actor.hostId(),
                    ctx.getCustomerId(),
                    json.writeValueAsString(outboxPayload),
                    MAX_OUTBOX_ATTEMPTS,
                    issuedAt);
            var savedOutbox = outboxRepository.findByInvoiceIdAndEventType(invoiceId, "NEW_INVOICE").orElse(null);
            if (savedOutbox != null) {
                outboxId = savedOutbox.getId();
                notificationStatus = savedOutbox.getStatus().name();
                events.publishEvent(new InvoiceIssuedNotificationEvent(outboxId));
            }
        }

        var result = new IssuanceResult(
                invoiceId,
                ctx.getPeriodId(),
                invoiceNumber,
                paymentReference,
                "ISSUED",
                ctx.getInvoiceVersion() + 1,
                issuedAt,
                actor.accountId(),
                due,
                total,
                paidAmount,
                remaining,
                paymentStatus,
                isPastDue && acknowledged,
                pastDueReason,
                payment.mode(),
                false,
                false,
                sendNotification,
                notificationStatus,
                outboxId,
                "Phát hành hóa đơn thành công.");

        if (idempotencyKey != null) {
            requestRepository.markCompleted(actor.hostId(), idempotencyKey, json.writeValueAsString(result), issuedAt);
        }
        return new KeyExecution(result, false);
    }

    private IssuanceContext loadAccessibleContext(UUID invoiceId, Actor actor) {
        var ctx = invoiceRepository.findIssuanceContext(invoiceId, actor.hostId()).orElse(null);
        if (ctx == null) {
            throw inaccessible(invoiceId, actor);
        }
        return ctx;
    }

    private InvoiceIssuanceFailure inaccessible(UUID invoiceId, Actor actor) {
        var scope = invoiceRepository.findScopeView(invoiceId).orElse(null);
        if (scope == null) {
            return new InvoiceIssuanceFailure(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND",
                    "Hóa đơn không tồn tại hoặc chưa được phát hành.");
        }
        if (scope.getHostId() == null || !actor.hostId().equals(scope.getHostId())) {
            log.warn("Invoice issuance access denied for account {} and invoice {}", actor.accountId(), invoiceId);
            return new InvoiceIssuanceFailure(HttpStatus.FORBIDDEN, "INVOICE_ACCESS_DENIED",
                    "Bạn không có quyền truy cập vào hóa đơn này.");
        }
        return new InvoiceIssuanceFailure(HttpStatus.CONFLICT, "INVOICE_INVALID_CONTEXT",
                "Liên kết hợp đồng, phòng hoặc kỳ tính tiền của hóa đơn không hợp lệ.");
    }

    private void validateRelationalContext(IssuanceContext ctx, UUID hostId) {
        if (!isRelationalValid(ctx, hostId)) {
            throw conflict("INVOICE_INVALID_CONTEXT",
                    "Hợp đồng, phòng hoặc kỳ tính tiền liên kết với hóa đơn không hợp lệ hoặc không nhất quán.");
        }
    }

    private boolean isRelationalValid(IssuanceContext ctx, UUID hostId) {
        return ctx.getPeriodId() != null
                && ctx.getContractId() != null
                && ctx.getRoomId() != null
                && ctx.getCustomerId() != null
                && ctx.getRentalStatus() != null
                && hostId.equals(ctx.getHostId())
                && hostId.equals(ctx.getRoomHostId())
                && hostId.equals(ctx.getCustomerHostId())
                && ctx.getTenancyFrom() != null
                && ctx.getFromDate() != null
                && ctx.getToDate() != null
                && ctx.getFromDate().isBefore(ctx.getToDate())
                && !ctx.getFromDate().isBefore(ctx.getTenancyFrom())
                && (ctx.getTenancyTo() == null
                    || ("ACTIVE".equals(ctx.getRentalStatus())
                        ? !ctx.getToDate().isAfter(ctx.getTenancyTo())
                        : ctx.getFromDate().isBefore(ctx.getTenancyTo())));
    }

    private Readiness evaluateDraftReadiness(IssuanceContext ctx, InvoiceDraftService.Review review) {
        if (!"OPEN".equals(ctx.getPeriodStatus())
                || invoiceRepository.existsOtherIssuedInvoiceInPeriod(ctx.getPeriodId(), ctx.getInvoiceId())) {
            return Readiness.invalid("INVOICE_PERIOD_SEALED",
                    "Kỳ tính tiền đã được niêm phong hoặc đã có hóa đơn chính thức khác.");
        }
        if (review.calculation() == null) {
            return Readiness.invalid("INVOICE_RECALCULATION_REQUIRED",
                    "Hóa đơn chưa có kết quả tính toán theo UC49. Hãy quay lại UC48 để tính toán và xác nhận.");
        }
        if (review.requiresRecalculation() || review.stale()) {
            return Readiness.invalid("INVOICE_STALE_SOURCE",
                    "Dữ liệu nguồn đã thay đổi sau lần tính toán gần nhất. Hãy quay lại UC48 để tính lại.");
        }
        var calc = review.calculation();
        if (calc.status() == InvoiceDraftService.Status.INCOMPLETE) {
            return Readiness.invalid("INVOICE_CALCULATION_INCOMPLETE",
                    "Hóa đơn còn thiếu dữ liệu tính toán (chỉ số công tơ, số lượng hoặc đơn giá). Hãy xử lý tại UC48.");
        }
        if (calc.status() == InvoiceDraftService.Status.INVALID) {
            return Readiness.invalid("INVOICE_CALCULATION_INVALID",
                    "Hóa đơn có vấn đề tính toán không hợp lệ ngăn phát hành. Hãy xử lý tại UC48.");
        }
        if (calc.lines() == null || calc.lines().isEmpty()) {
            return Readiness.invalid("INVOICE_NO_LINES",
                    "Hóa đơn chưa có dòng chi phí hợp lệ nào. Hãy hoàn thiện tại UC48 trước khi phát hành.");
        }
        if (calc.total() == null || calc.total() < 0) {
            return Readiness.invalid("INVOICE_INVALID_TOTAL",
                    "Tổng giá trị hóa đơn chưa được xác định hoặc nhỏ hơn 0.");
        }
        long summed = 0L;
        for (var line : calc.lines()) {
            if (line == null || line.value() == null || line.value().amount() == null) {
                return Readiness.invalid("INVOICE_INVALID_TOTAL",
                        "Tồn tại dòng chi phí chưa xác định thành tiền hợp lệ.");
            }
            try {
                summed = Math.addExact(summed, line.value().amount());
            } catch (ArithmeticException ex) {
                return Readiness.invalid("INVOICE_INVALID_TOTAL", "Tổng tiền vượt quá giới hạn lưu trữ.");
            }
        }
        if (summed != calc.total()) {
            return Readiness.invalid("INVOICE_INVALID_TOTAL",
                    "Tổng giá trị hóa đơn không khớp với tổng các dòng chi phí đã làm tròn.");
        }
        return Readiness.ok();
    }

    private PaymentResolution resolvePaymentForReview(IssuanceContext ctx, Long total) {
        if (total == null) {
            return new PaymentResolution(null, false, false, null);
        }
        if (total == 0L) {
            return new PaymentResolution(null, false, false, null);
        }
        var policy = policyRepository.findById(ctx.getRoomId()).orElse(null);
        if (policy == null || !ctx.getHostId().equals(policy.getHostId())
                || (!policy.isAllowCash() && !policy.isAllowTransfer())) {
            return new PaymentResolution(null, false, false,
                    "Phòng chưa có phương thức thanh toán khả dụng theo cấu hình UC42.");
        }

        var cash = loadActiveSource(policy.getCashDefault(), ctx.getHostId(), FundingType.CASH);
        var bank = loadActiveSource(policy.getBankDefault(), ctx.getHostId(), FundingType.BANK);
        String bin = resolveBankBin(bank);

        boolean cashReady = policy.isAllowCash() && cash != null;
        boolean bankReady = policy.isAllowTransfer() && bank != null && bin != null;

        if (policy.isAllowCash() && !policy.isAllowTransfer()) {
            if (!cashReady) {
                return new PaymentResolution(null, false, false,
                        "Phương thức tiền mặt chưa có nguồn tiền hợp lệ đang hoạt động.");
            }
            var instructions = new PaymentInstructions(ctx.getRoomId(), policy.getVersion(), true, false,
                    new PaymentInstructions.CashRecipient(cash.getId(), cash.getName()), null);
            return new PaymentResolution(instructions, false, false, null);
        }

        if (!policy.isAllowCash() && policy.isAllowTransfer()) {
            if (!bankReady) {
                return new PaymentResolution(null, true, false,
                        "Phòng chỉ hỗ trợ chuyển khoản nhưng tài khoản nhận tiền chưa hợp lệ hoặc đã ngừng hoạt động.");
            }
            var bankName = supportedBankRepository.findById(bank.getBankDetails().getBankCode())
                    .map(SupportedBank::getName).orElse(bank.getBankDetails().getBankCode());
            var instructions = new PaymentInstructions(ctx.getRoomId(), policy.getVersion(), false, true,
                    null, new PaymentInstructions.BankRecipient(bank.getId(), bank.getName(),
                            bank.getBankDetails().getBankCode(), bankName,
                            bank.getBankDetails().getAccountNumber(), bank.getBankDetails().getAccountHolder()));
            return new PaymentResolution(instructions, false, false, null);
        }

        // Both cash and transfer enabled
        if (!cashReady && !bankReady) {
            return new PaymentResolution(null, true, false,
                    "Cả nguồn tiền mặt và tài khoản chuyển khoản của phòng đều không khả dụng.");
        }
        if (!cashReady) {
            return new PaymentResolution(null, false, false,
                    "Nguồn tiền mặt mặc định của phòng không còn hoạt động.");
        }
        if (!bankReady) {
            var cashOnlyInstructions = new PaymentInstructions(ctx.getRoomId(), policy.getVersion(), true, false,
                    new PaymentInstructions.CashRecipient(cash.getId(), cash.getName()), null);
            return new PaymentResolution(cashOnlyInstructions, true, true, null);
        }

        var bankName = supportedBankRepository.findById(bank.getBankDetails().getBankCode())
                .map(SupportedBank::getName).orElse(bank.getBankDetails().getBankCode());
        var instructions = new PaymentInstructions(ctx.getRoomId(), policy.getVersion(), true, true,
                new PaymentInstructions.CashRecipient(cash.getId(), cash.getName()),
                new PaymentInstructions.BankRecipient(bank.getId(), bank.getName(),
                        bank.getBankDetails().getBankCode(), bankName,
                        bank.getBankDetails().getAccountNumber(), bank.getBankDetails().getAccountHolder()));
        return new PaymentResolution(instructions, false, false, null);
    }

    private PaymentExecution resolveAndLockPaymentForIssuance(IssuanceContext ctx, UUID hostId, long total,
            ConfirmedPaymentMode requestedMode) {
        if (total == 0L) {
            return new PaymentExecution(null, null, ConfirmedPaymentMode.POLICY_DEFAULT);
        }

        RoomPaymentPolicy policy = policyRepository.findById(ctx.getRoomId()).orElse(null);
        if (policy == null || !hostId.equals(policy.getHostId())
                || (!policy.isAllowCash() && !policy.isAllowTransfer())) {
            throw conflict("INVOICE_NO_PAYMENT_METHOD",
                    "Phòng chưa có phương thức thanh toán khả dụng theo cấu hình UC42.");
        }

        var sourceIds = new ArrayList<UUID>();
        if (policy.getCashDefault() != null)
            sourceIds.add(policy.getCashDefault().getId());
        if (policy.getBankDefault() != null)
            sourceIds.add(policy.getBankDefault().getId());

        var lockedSources = new HashMap<UUID, FundingSource>();
        for (UUID sourceId : sourceIds.stream().distinct().sorted(Comparator.comparing(UUID::toString)).toList()) {
            fundingSourceRepository.lock(hostId, sourceId).ifPresent(src -> lockedSources.put(sourceId, src));
        }

        FundingSource cash = policy.isAllowCash() && policy.getCashDefault() != null
                ? lockedSources.get(policy.getCashDefault().getId())
                : null;
        FundingSource bank = policy.isAllowTransfer() && policy.getBankDefault() != null
                ? lockedSources.get(policy.getBankDefault().getId())
                : null;

        boolean cashReady = policy.isAllowCash() && cash != null && cash.isActive()
                && cash.getType() == FundingType.CASH;
        String bankBin = null;
        String bankName = null;
        if (policy.isAllowTransfer() && bank != null && bank.isActive() && bank.getType() == FundingType.BANK
                && bank.getBankDetails() != null) {
            var bankInfo = supportedBankRepository.findById(bank.getBankDetails().getBankCode()).orElse(null);
            if (bankInfo != null && bankInfo.getBin() != null && !bankInfo.getBin().isBlank()) {
                bankBin = bankInfo.getBin();
                bankName = bankInfo.getName();
            }
        }
        boolean bankReady = policy.isAllowTransfer() && bankBin != null;

        if (policy.isAllowCash() && !policy.isAllowTransfer()) {
            if (!cashReady) {
                throw conflict("INVOICE_NO_PAYMENT_METHOD", "Nguồn tiền mặt mặc định của phòng không khả dụng.");
            }
            var instructions = new PaymentInstructions(ctx.getRoomId(), policy.getVersion(), true, false,
                    new PaymentInstructions.CashRecipient(cash.getId(), cash.getName()), null);
            return new PaymentExecution(instructions, null, ConfirmedPaymentMode.POLICY_DEFAULT);
        }

        if (!policy.isAllowCash() && policy.isAllowTransfer()) {
            if (!bankReady) {
                throw conflict("INVOICE_NO_PAYMENT_METHOD",
                        "Tài khoản ngân hàng nhận tiền của phòng chưa hợp lệ, ngừng hoạt động hoặc thiếu mã BIN.");
            }
            var instructions = new PaymentInstructions(ctx.getRoomId(), policy.getVersion(), false, true,
                    null, new PaymentInstructions.BankRecipient(bank.getId(), bank.getName(),
                            bank.getBankDetails().getBankCode(), bankName,
                            bank.getBankDetails().getAccountNumber(), bank.getBankDetails().getAccountHolder()));
            return new PaymentExecution(instructions, bankBin, ConfirmedPaymentMode.POLICY_DEFAULT);
        }

        // Both enabled
        if (!cashReady) {
            throw conflict("INVOICE_NO_PAYMENT_METHOD", "Nguồn tiền mặt mặc định của phòng không còn hoạt động.");
        }
        if (!bankReady) {
            if (requestedMode == ConfirmedPaymentMode.CASH_ONLY_OVERRIDE) {
                var instructions = new PaymentInstructions(ctx.getRoomId(), policy.getVersion(), true, false,
                        new PaymentInstructions.CashRecipient(cash.getId(), cash.getName()), null);
                return new PaymentExecution(instructions, null, ConfirmedPaymentMode.CASH_ONLY_OVERRIDE);
            }
            throw conflict("INVOICE_TRANSFER_UNAVAILABLE_CONFIRM_CASH",
                    "Phương thức chuyển khoản hiện không khả dụng. Hãy cập nhật tài khoản ngân hàng hoặc xác nhận phát hành chỉ với tiền mặt.");
        }

        if (requestedMode == ConfirmedPaymentMode.CASH_ONLY_OVERRIDE) {
            var instructions = new PaymentInstructions(ctx.getRoomId(), policy.getVersion(), true, false,
                    new PaymentInstructions.CashRecipient(cash.getId(), cash.getName()), null);
            return new PaymentExecution(instructions, null, ConfirmedPaymentMode.CASH_ONLY_OVERRIDE);
        }

        var instructions = new PaymentInstructions(ctx.getRoomId(), policy.getVersion(), true, true,
                new PaymentInstructions.CashRecipient(cash.getId(), cash.getName()),
                new PaymentInstructions.BankRecipient(bank.getId(), bank.getName(),
                        bank.getBankDetails().getBankCode(), bankName,
                        bank.getBankDetails().getAccountNumber(), bank.getBankDetails().getAccountHolder()));
        return new PaymentExecution(instructions, bankBin, ConfirmedPaymentMode.POLICY_DEFAULT);
    }

    private FundingSource loadActiveSource(FundingSource ref, UUID hostId, FundingType expectedType) {
        if (ref == null)
            return null;
        return fundingSourceRepository.findByIdAndHostId(ref.getId(), hostId)
                .filter(src -> src.isActive() && src.getType() == expectedType)
                .orElse(null);
    }

    private String resolveBankBin(FundingSource bank) {
        if (bank == null || bank.getBankDetails() == null || bank.getBankDetails().getBankCode() == null)
            return null;
        return supportedBankRepository.findById(bank.getBankDetails().getBankCode())
                .map(SupportedBank::getBin)
                .filter(bin -> bin != null && !bin.isBlank())
                .orElse(null);
    }

    private IssuanceResult buildResultFromIssuedContext(IssuanceContext ctx, UUID hostId,
            boolean alreadyIssued, boolean replayed, String message) {
        Snapshot snap = readSnapshotSafe(ctx.getIssuedSnapshot());
        long total = snap != null ? snap.total() : 0L;
        long paidAmount = invoiceRepository.sumConfirmedPayments(ctx.getInvoiceId(), hostId);
        long remaining = Math.max(0L, total - paidAmount);
        InvoicePaymentStatus paymentStatus = computePaymentStatus(total, paidAmount, remaining);

        var outbox = outboxRepository.findByInvoiceIdAndEventType(ctx.getInvoiceId(), "NEW_INVOICE").orElse(null);
        ConfirmedPaymentMode mode = ConfirmedPaymentMode.POLICY_DEFAULT;
        if (ctx.getConfirmedPaymentMode() != null) {
            try {
                mode = ConfirmedPaymentMode.valueOf(ctx.getConfirmedPaymentMode());
            } catch (IllegalArgumentException ignored) {
                mode = ConfirmedPaymentMode.POLICY_DEFAULT;
            }
        }

        return new IssuanceResult(
                ctx.getInvoiceId(),
                ctx.getPeriodId(),
                ctx.getInvoiceNumber(),
                ctx.getPaymentReference(),
                ctx.getLifecycle(),
                ctx.getInvoiceVersion(),
                ctx.getIssuedAt(),
                ctx.getIssuedBy(),
                ctx.getDueDate(),
                total,
                paidAmount,
                remaining,
                paymentStatus,
                Boolean.TRUE.equals(ctx.getDraftPastDueConfirmed()) || ctx.getPastDueReason() != null,
                ctx.getPastDueReason(),
                mode,
                alreadyIssued,
                replayed,
                outbox != null,
                outbox != null ? outbox.getStatus().name() : "NOT_REQUESTED",
                outbox != null ? outbox.getId() : null,
                message);
    }

    private String determineInvoiceNumber(IssuanceContext ctx, UUID invoiceId, int attempt) {
        String existing = ctx.getInvoiceNumber();
        if (existing != null && !existing.isBlank() && !invoiceRepository.existsOtherWithNumber(existing, invoiceId)) {
            return existing;
        }
        String candidate = attempt == 0 ? formatInvoiceNumber(invoiceId) : formatInvoiceNumber(UUID.randomUUID());
        for (int i = 0; i < MAX_COLLISION_RETRIES; i++) {
            if (!invoiceRepository.existsOtherWithNumber(candidate, invoiceId)) {
                return candidate;
            }
            candidate = formatInvoiceNumber(UUID.randomUUID());
        }
        return candidate;
    }

    private String determinePaymentReference(IssuanceContext ctx, UUID invoiceId, int attempt) {
        String existing = ctx.getPaymentReference();
        if (existing != null && !existing.isBlank()
                && !invoiceRepository.existsOtherWithPaymentReference(existing, invoiceId)) {
            return existing;
        }
        String candidate = attempt == 0 ? formatPaymentReference(invoiceId) : formatPaymentReference(UUID.randomUUID());
        for (int i = 0; i < MAX_COLLISION_RETRIES; i++) {
            if (!invoiceRepository.existsOtherWithPaymentReference(candidate, invoiceId)) {
                return candidate;
            }
            candidate = formatPaymentReference(UUID.randomUUID());
        }
        return candidate;
    }

    private static String formatInvoiceNumber(UUID id) {
        return "HD" + id.toString().replace("-", "").toUpperCase(Locale.ROOT);
    }

    private static String formatPaymentReference(UUID id) {
        String compact = id.toString().replace("-", "");
        String base36 = new BigInteger(compact, 16).toString(36).toUpperCase(Locale.ROOT);
        return base36.length() <= 25 ? base36 : base36.substring(0, 25);
    }

    private static InvoicePaymentStatus computePaymentStatus(long total, long paid, long remaining) {
        if (total == 0L || remaining == 0L)
            return InvoicePaymentStatus.PAID;
        return paid == 0L ? InvoicePaymentStatus.UNPAID : InvoicePaymentStatus.PARTIALLY_PAID;
    }

    private LineTotals summarizeLineAmounts(InvoiceDraftService.Calculation calc) {
        if (calc == null || calc.lines() == null) {
            return new LineTotals(null, 0L, 0L, false);
        }
        long subtotal = 0L;
        long surcharges = 0L;
        long discounts = 0L;
        boolean rentWaived = false;
        for (var line : calc.lines()) {
            if (line == null || line.value() == null || line.value().amount() == null)
                continue;
            long amt = line.value().amount();
            if (line.key() != null && line.key().startsWith("rent-waiver:")) {
                rentWaived = true;
            }
            if (amt >= 0) {
                subtotal += amt;
                if (line.key() != null && (line.key().startsWith("adjustment:") || line.key().startsWith("manual:"))) {
                    surcharges += amt;
                }
            } else {
                discounts += Math.abs(amt);
            }
        }
        return new LineTotals(subtotal, surcharges, discounts, rentWaived);
    }

    private List<String> resolveAvailableChannels(IssuanceContext ctx) {
        var channels = new ArrayList<String>();
        if (ctx.getCustomerAccountId() != null)
            channels.add("IN_APP");
        if (ctx.getCustomerEmail() != null && !ctx.getCustomerEmail().isBlank())
            channels.add("EMAIL");
        return List.copyOf(channels);
    }

    private Snapshot readSnapshotSafe(String raw) {
        if (raw == null || raw.isBlank())
            return null;
        try {
            return json.readValue(raw, Snapshot.class);
        } catch (RuntimeException ex) {
            log.warn("Failed to parse issued_snapshot JSON", ex);
            return null;
        }
    }

    private String computeRequestHash(UUID invoiceId, IssueCommand cmd) {
        String raw = String.join("|",
                String.valueOf(invoiceId),
                String.valueOf(cmd.dueDate()),
                String.valueOf(cmd.confirmPastDue()),
                String.valueOf(cmd.version()),
                String.valueOf(cmd.sourceFingerprint()),
                String.valueOf(cmd.pastDueReason() == null ? null : cmd.pastDueReason().strip()),
                String.valueOf(cmd.sendNotification()),
                String.valueOf(cmd.confirmedPaymentMode()));
        return sha256Hex(raw);
    }

    private static String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static boolean isIdentifierUniqueViolation(Throwable error) {
        Throwable cursor = error;
        while (cursor != null) {
            String msg = cursor.getMessage();
            if (msg != null
                    && (msg.contains("invoices_number_key") || msg.contains("invoices_payment_reference_key"))) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private static InvoiceIssuanceFailure bad(String code, String message) {
        return new InvoiceIssuanceFailure(HttpStatus.BAD_REQUEST, code, message);
    }

    private static InvoiceIssuanceFailure conflict(String code, String message) {
        return new InvoiceIssuanceFailure(HttpStatus.CONFLICT, code, message);
    }

    private record Readiness(boolean validCalculation, String errorCode, String blockingMessage) {
        static Readiness ok() {
            return new Readiness(true, null, null);
        }

        static Readiness invalid(String code, String message) {
            return new Readiness(false, code, message);
        }
    }

    private record PaymentResolution(PaymentInstructions instructions, boolean transferUnavailable,
            boolean canConfirmCashOnly, String blockingMessage) {
    }

    private record PaymentExecution(PaymentInstructions instructions, String bankBin, ConfirmedPaymentMode mode) {
    }

    private record LineTotals(Long subtotalBeforeDiscounts, long surchargeTotal, long discountTotal,
            boolean rentWaived) {
    }

    private record KeyExecution(IssuanceResult result, boolean alreadyIssuedBeforeKey) {
    }
}
