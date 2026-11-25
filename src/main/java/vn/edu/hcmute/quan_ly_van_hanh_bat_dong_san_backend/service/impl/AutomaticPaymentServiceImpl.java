package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AutomaticPaymentRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutomaticPaymentService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BankingProvider;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentSession.State.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentConnection.State.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentEvent.Decision.*;

@Service
@Slf4j
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class AutomaticPaymentServiceImpl implements AutomaticPaymentService, AutomaticPaymentService.MockIngress {
    private static final Duration SESSION_TTL = Duration.ofMinutes(10);
    private static final String MANUAL = "Bạn vẫn có thể chuyển khoản, dùng VietQR và xác nhận thanh toán thủ công.";
    private static final String UNAVAILABLE = "Hiện chưa thể kết nối với dịch vụ xác nhận thanh toán tự động. Vui lòng thử lại sau.";

    private final FundingAccess access;
    private final FundingSourceRepository sources;
    private final AutomaticPaymentRepository repository;
    private final ObjectProvider<BankingProvider> providers;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public AutomaticPaymentServiceImpl(FundingAccess access, FundingSourceRepository sources,
                                       AutomaticPaymentRepository repository, ObjectProvider<BankingProvider> providers,
                                       Clock clock, PlatformTransactionManager manager) {
        this.access = access;
        this.sources = sources;
        this.repository = repository;
        this.providers = providers;
        this.clock = clock;
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public Status get(UUID sourceId) {
        var host = access.requireHost();
        return transaction.execute(tx -> status(source(host, sourceId, false)));
    }

    @Override
    public Setup start(UUID sourceId, boolean confirmed) {
        confirm(confirmed);
        var host = access.requireHost();
        var provider = providers.getIfAvailable();
        var code = UUID.randomUUID().toString();
        var id = UUID.randomUUID();
        var expired = transaction.execute(tx -> {
            source(host, sourceId, true);
            return repository.pendingSession(sourceId)
                    .filter(session -> session.getState() == CLEANUP_PENDING || !session.getExpiresAt().isAfter(now()))
                    .map(session -> {
                        session.transition(CLEANUP_PENDING);
                        return session;
                    }).orElse(null);
        });
        if (expired != null) finishCleanup(expired, provider);

        var reservation = transaction.execute(tx -> {
            var source = source(host, sourceId, true);
            requireEligible(source, provider);
            var existing = repository.current(sourceId).orElse(null);
            if (existing != null && (existing.getState() == REVOCATION_PENDING || !matches(existing, provider))) {
                throw conflict("UC41_UNLINK_REQUIRED", "Vui lòng hoàn tất hủy liên kết trước khi thiết lập.");
            }
            if (repository.pendingSession(sourceId).isPresent()) {
                throw conflict("UC41_SESSION_IN_PROGRESS", "Quá trình thiết lập đang được thực hiện hoặc đang chờ dọn dẹp.");
            }
            var session = new AutomaticPaymentSession(id, source, host, provider.name(), provider.mode(),
                    hash(code), now().plus(SESSION_TTL));
            repository.persist(session);
            return new Reservation(session, account(source, provider));
        });

        try {
            String path = startWithProvider(provider, new BankingProvider.Start(id, sourceId, code, reservation.account()));
            transaction.executeWithoutResult(tx -> {
                source(host, sourceId, true);
                requireSameHost(host);
                var session = pending(sourceId, id);
                if (session.getState() != STARTING) throw invalidSession(sourceId, id);
                session.transition(OPEN);
            });
            return new Setup(id, path, code, reservation.session().getExpiresAt(), provider.name(), provider.mode());
        } catch (RuntimeException failure) {
            abandon(reservation.session(), provider);
            throw failure;
        }
    }

    private String startWithProvider(BankingProvider provider, BankingProvider.Start request) {
        try {
            return provider.start(request);
        } catch (RuntimeException failure) {
            log.warn("UC41 provider start failed: provider={}, failure={}", provider.name(), failure.getClass().getSimpleName());
            throw unavailable();
        }
    }

    @Override
    public Status cancel(UUID sourceId, UUID sessionId) {
        var host = access.requireHost();
        var session = transaction.execute(tx -> {
            source(host, sourceId, true);
            var pending = pending(sourceId, sessionId);
            if ((pending.getState() == STARTING || pending.getState() == VERIFYING || pending.getState() == CANCEL_REQUESTED)
                    && pending.getExpiresAt().isAfter(now())) {
                pending.transition(CANCEL_REQUESTED);
                return null;
            }
            pending.transition(CLEANUP_PENDING);
            return pending;
        });
        if (session != null) finishCleanup(session, providers.getIfAvailable());
        return get(sourceId);
    }

    @Override
    public Status completeMock(UUID sourceId, UUID sessionId, String code, String bankCode, String accountNumber,
                               boolean granted) {
        var provider = mockProvider();
        return completeLink(sourceId, sessionId, code, provider, () -> provider.verify(bankCode, accountNumber, granted));
    }

    private Status completeLink(UUID sourceId, UUID sessionId, String code, BankingProvider provider,
                                Supplier<BankingProvider.VerifiedLink> verify) {
        var host = access.requireHost();
        var claim = transaction.execute(tx -> {
            var source = source(host, sourceId, true);
            requireSameHost(host);
            var session = pending(sourceId, sessionId);
            if (session.getState() != OPEN || !session.getHostId().equals(host)
                    || !session.getProvider().equals(provider.name()) || !session.getMode().equals(provider.mode())
                    || !MessageDigest.isEqual(session.getCodeHash().getBytes(StandardCharsets.US_ASCII),
                    hash(code).getBytes(StandardCharsets.US_ASCII))) {
                throw invalidSession(sourceId, sessionId);
            }
            if (!session.getExpiresAt().isAfter(now())) {
                session.transition(CLEANUP_PENDING);
                return new Claim(session, null, invalidSession(sourceId, sessionId));
            }
            if (source.getVersion() != session.getSourceVersion()) {
                session.transition(CLEANUP_PENDING);
                return new Claim(session, null, FundingFailure.stale());
            }
            session.transition(VERIFYING);
            return new Claim(session, account(source, provider), null);
        });
        if (claim.rejection() != null) {
            finishCleanup(claim.session(), provider);
            throw claim.rejection();
        }
        try {
            var link = verify.get();
            if (link == null) throw conflict("UC41_ACCESS_DENIED", "Cấp quyền kết nối không thành công.");
            requireMatchingAccount(claim.account(), link);
            if (!providerHealthy(provider, link.externalId())) {
                throw new FundingFailure(HttpStatus.SERVICE_UNAVAILABLE, "UC41_VERIFICATION_UNAVAILABLE",
                        "Không thể xác minh khả năng tiếp nhận dữ liệu giao dịch.");
            }
            return transaction.execute(tx -> activate(host, sourceId, sessionId, provider, link));
        } catch (RuntimeException failure) {
            abandon(claim.session(), provider);
            if (failure instanceof DataIntegrityViolationException integrity
                    && violated(integrity, "uk_automatic_payment_external_connection")) throw duplicateLink();
            throw failure;
        }
    }

    private Status activate(UUID host, UUID sourceId, UUID sessionId, BankingProvider provider,
                            BankingProvider.VerifiedLink link) {
        var source = source(host, sourceId, true);
        requireSameHost(host);
        var session = pending(sourceId, sessionId);
        if (session.getState() != VERIFYING || !session.getExpiresAt().isAfter(now())) throw invalidSession(sourceId, sessionId);
        if (source.getVersion() != session.getSourceVersion()) throw FundingFailure.stale();
        requireEligible(source, provider);
        requireMatchingAccount(account(source, provider), link);
        var previous = repository.current(sourceId).orElse(null);
        if (previous != null && previous.getState() == REVOCATION_PENDING) throw staleConnection();
        if (repository.externalIdInUse(provider.name(), provider.mode(), link.externalId(), sourceId)) throw duplicateLink();
        var time = now();
        boolean enabled = previous == null || previous.isEnabled();
        if (previous != null) {
            repository.closeWindow(previous.getId(), time);
            previous.close(time);
            repository.flush();
        }
        var connection = new AutomaticPaymentConnection(session, link.externalId(), enabled, time);
        repository.persist(connection);
        if (enabled) repository.persist(new AutomaticPaymentWindow(connection.getId(), time));
        session.transition(COMPLETED);
        repository.flush();
        return status(source);
    }

    private static void requireMatchingAccount(BankingProvider.Account account, BankingProvider.VerifiedLink link) {
        if (!Objects.equals(account.bankCode(), link.bankCode())
                || !Objects.equals(account.accountNumber(), link.accountNumber())) {
            throw conflict("UC41_ACCOUNT_MISMATCH", "Tài khoản ngân hàng liên kết không trùng khớp với nguồn tiền đã chọn.");
        }
    }

    @Override
    public Status check(UUID sourceId) {
        return check(sourceId, false);
    }

    @Override
    public Status resume(UUID sourceId) {
        return check(sourceId, true);
    }

    private Status check(UUID sourceId, boolean resume) {
        var host = access.requireHost();
        var provider = providers.getIfAvailable();
        var snapshot = transaction.execute(tx -> {
            var source = source(host, sourceId, true);
            if (resume) requireEligible(source, provider);
            var connection = connection(sourceId);
            requireUsable(connection, provider);
            return new Snapshot(connection.getId(), connection.getVersion(), source.getVersion(), connection.getExternalId(), true);
        });
        boolean healthy = providerHealthy(provider, snapshot.externalId());
        var result = transaction.execute(tx -> {
            var source = source(host, sourceId, true);
            requireSameHost(host);
            var connection = repository.current(sourceId).orElseThrow(AutomaticPaymentServiceImpl::staleConnection);
            if (!snapshot.id().equals(connection.getId()) || snapshot.version() != connection.getVersion()
                    || snapshot.sourceVersion() != source.getVersion()) throw staleConnection();
            if (resume) requireEligible(source, provider);
            var time = now();
            boolean wasHealthy = connection.getState() == HEALTHY;
            boolean wasEnabled = connection.isEnabled();
            boolean operational = healthy && source.isActive() && wasHealthyOrRecoverable(connection);
            connection.checked(operational, time);
            if (!operational) repository.closeWindow(connection.getId(), time);
            if (operational && (resume || wasEnabled)) {
                connection.changeEnabled(true);
                if (!wasHealthy || !wasEnabled) repository.persist(new AutomaticPaymentWindow(connection.getId(), time));
            }
            return status(source);
        });
        if (resume && !"HEALTHY".equals(result.state())) {
            throw conflict("UC41_RESUME_FAILED", "Không thể bật lại kết nối. Vui lòng kiểm tra hoặc thiết lập lại kết nối.");
        }
        return result;
    }

    private boolean wasHealthyOrRecoverable(AutomaticPaymentConnection connection) {
        return connection.getState() != AutomaticPaymentConnection.State.RELINK_REQUIRED;
    }

    @Override
    public Status pause(UUID sourceId, boolean confirmed) {
        confirm(confirmed);
        var host = access.requireHost();
        return transaction.execute(tx -> {
            var source = source(host, sourceId, true);
            var connection = connection(sourceId);
            if (connection.getState() == REVOCATION_PENDING) throw staleConnection();
            connection.changeEnabled(false);
            repository.closeWindow(connection.getId(), now());
            return status(source);
        });
    }

    @Override
    public Status unlink(UUID sourceId, boolean confirmed) {
        confirm(confirmed);
        var host = access.requireHost();
        var provider = providers.getIfAvailable();
        var reservation = transaction.execute(tx -> {
            var source = source(host, sourceId, true);
            if (repository.pendingSession(sourceId).isPresent()) {
                throw conflict("UC41_SESSION_IN_PROGRESS", "Vui lòng hủy phiên thiết lập trước khi hủy liên kết.");
            }
            var connection = repository.current(sourceId).orElse(null);
            if (connection == null) return null;
            connection.requestRevocation();
            repository.closeWindow(connection.getId(), now());
            repository.flush();
            return new Snapshot(connection.getId(), connection.getVersion(), source.getVersion(), connection.getExternalId(),
                    matches(connection, provider));
        });
        if (reservation == null) return get(sourceId);
        var revoked = revoke(reservation, provider);
        return transaction.execute(tx -> {
            var source = source(host, sourceId, true);
            requireSameHost(host);
            var current = repository.current(sourceId).orElse(null);
            if (current == null || !reservation.id().equals(current.getId())) return status(source);
            if (reservation.version() != current.getVersion() || current.getState() != REVOCATION_PENDING) {
                throw staleConnection();
            }
            if (revoked) current.close(now());
            return status(source);
        });
    }

    @Override
    public EventResult acceptMock(UUID sourceId, UUID connectionId, String eventId, Instant occurredAt,
                                  boolean manuallyHandled, String key) {
        var provider = mockProvider();
        if (!provider.acceptsWebhookKey(key)) {
            log.warn("UC41 rejected mock webhook authentication");
            throw new FundingFailure(HttpStatus.UNAUTHORIZED, "UC41_INVALID_EVENT", "Không xác minh được sự kiện.");
        }
        return acceptEvent(sourceId, connectionId, eventId, occurredAt, manuallyHandled, provider);
    }

    private EventResult acceptEvent(UUID sourceId, UUID connectionId, String eventId, Instant occurredAt,
                                    boolean manuallyHandled, BankingProvider provider) {
        var host = access.requireHost();
        return transaction.execute(tx -> {
            var source = source(host, sourceId, true);
            requireSameHost(host);
            var connection = connection(sourceId);
            if (!connection.getId().equals(connectionId) || !matches(connection, provider)
                    || connection.getState() == REVOCATION_PENDING) throw staleConnection();
            var existing = repository.event(connection, eventId).orElse(null);
            if (existing != null) return eventResult(existing, true);
            var timestamp = occurredAt == null ? null : occurredAt.truncatedTo(ChronoUnit.MICROS);
            boolean trusted = timestamp != null && !timestamp.isAfter(now());
            boolean eligible = trusted && source.isActive() && repository.wasEnabled(connectionId, timestamp);
            var decision = manuallyHandled ? ALREADY_HANDLED : eligible ? ELIGIBLE_FOR_RECONCILIATION : MANUAL_REVIEW;
            var event = new AutomaticPaymentEvent(connection, eventId, trusted ? timestamp : null, decision);
            repository.persist(event);
            return eventResult(event, false);
        });
    }

    private static EventResult eventResult(AutomaticPaymentEvent event, boolean duplicate) {
        return new EventResult(event.getSourceId(), event.getConnectionId(), event.getProvider(), event.getMode(),
                event.getEventId(), event.getOccurredAt(), event.getDecision(), duplicate);
    }

    private Status status(FundingSource source) {
        var provider = providers.getIfAvailable();
        var eligibility = eligibility(source, provider);
        var current = repository.current(source.getId()).orElse(null);
        var pending = repository.pendingSession(source.getId()).orElse(null);
        boolean canStart = pending == null || pending.getState() == CLEANUP_PENDING || !pending.getExpiresAt().isAfter(now());
        var actions = new ArrayList<String>();
        if (pending != null) actions.add("CANCEL_SESSION");
        if (current == null) {
            if (canStart && source.isActive() && eligibility == BankingProvider.Eligibility.SUPPORTED) actions.add("SETUP");
            String state = pending == null ? "NOT_CONFIGURED" : pending.getState().name();
            return new Status(source.getId(), null, provider == null ? null : provider.name(),
                    provider == null ? "DISABLED" : provider.mode(), state, false, eligibility,
                    source.isActive() ? eligibilityReason(eligibility) : "Nguồn tiền đang ngừng hoạt động.", MANUAL,
                    null, null, pending == null ? null : pending.getId(), pending == null ? null : pending.getState().name(),
                    null, List.copyOf(actions));
        }
        String reason = null;
        String guidance = MANUAL;
        if (current.getState() == REVOCATION_PENDING) {
            reason = "Chưa hoàn tất thu hồi quyền truy cập.";
            guidance = "Thử hủy liên kết lại hoặc kiểm tra quyền truy cập tại nhà cung cấp. " + MANUAL;
            actions.add("UNLINK");
        } else {
            if (matches(current, provider)) {
                if (current.getState() != AutomaticPaymentConnection.State.RELINK_REQUIRED) actions.add("CHECK");
                if (source.isActive() && eligibility == BankingProvider.Eligibility.SUPPORTED) {
                    if (canStart) actions.add("REPAIR");
                    if (!current.isEnabled() && current.getState() != AutomaticPaymentConnection.State.RELINK_REQUIRED) actions.add("RESUME");
                }
            }
            if (current.isEnabled()) actions.add("PAUSE");
            if (pending == null) actions.add("UNLINK");
            if (current.getState() == AutomaticPaymentConnection.State.RELINK_REQUIRED) {
                reason = "Thông tin tài khoản ngân hàng đã thay đổi.";
                guidance = "Vui lòng thiết lập lại kết nối. " + MANUAL;
            } else if (current.getState() == DEGRADED) {
                reason = "Kết nối không còn khả dụng.";
                guidance = "Vui lòng kiểm tra hoặc khắc phục kết nối. " + MANUAL;
            } else if (!source.isActive()) {
                reason = "Nguồn tiền đang ngừng hoạt động.";
            } else {
                reason = eligibilityReason(eligibility);
            }
        }
        return new Status(source.getId(), current.getId(), current.getProvider(), current.getMode(),
                current.getState().name(), current.isEnabled(), eligibility, reason, guidance,
                current.getConnectedAt(), current.getCheckedAt(), pending == null ? null : pending.getId(),
                pending == null ? null : pending.getState().name(), null, List.copyOf(actions));
    }

    private static String eligibilityReason(BankingProvider.Eligibility eligibility) {
        return switch (eligibility) {
            case SUPPORTED -> null;
            case UNSUPPORTED -> "Tài khoản hiện chưa hỗ trợ xác nhận thanh toán tự động.";
            case UNKNOWN -> "Chưa đủ thông tin để xác định khả năng hỗ trợ.";
            case UNAVAILABLE -> "Dịch vụ xác nhận thanh toán tự động chưa khả dụng.";
        };
    }

    private FundingSource source(UUID host, UUID id, boolean lock) {
        return (lock ? sources.lock(host, id) : sources.findByIdAndHostId(id, host)).orElseThrow(() -> {
            if (sources.existsByIdAndHostIdNot(id, host)) log.warn("UC41 scope violation: hostId={}, sourceId={}", host, id);
            return FundingFailure.missing();
        });
    }

    private void requireSameHost(UUID expected) {
        if (!expected.equals(access.requireHost())) {
            throw new FundingFailure(HttpStatus.FORBIDDEN, "FORBIDDEN", "Không có quyền quản lý nguồn tiền.");
        }
    }

    private AutomaticPaymentSession pending(UUID sourceId, UUID sessionId) {
        return repository.pendingSession(sourceId).filter(session -> session.getId().equals(sessionId))
                .orElseThrow(() -> invalidSession(sourceId, sessionId));
    }

    private AutomaticPaymentConnection connection(UUID sourceId) {
        return repository.current(sourceId).orElseThrow(() -> conflict("UC41_NOT_CONFIGURED", "Chưa thiết lập kết nối."));
    }

    private BankingProvider.Eligibility eligibility(FundingSource source, BankingProvider provider) {
        if (source.getType() != FundingType.BANK) return BankingProvider.Eligibility.UNSUPPORTED;
        return provider == null ? BankingProvider.Eligibility.UNAVAILABLE : provider.eligibility(account(source, provider));
    }

    private static BankingProvider.Account account(FundingSource source, BankingProvider provider) {
        var bank = source.getBankDetails();
        // UC40 currently records the account number and bank but has no account-type field.
        return new BankingProvider.Account(bank == null ? null : bank.getBankCode(),
                bank == null ? null : bank.getAccountNumber(), null, provider.connectionMethod());
    }

    private void requireEligible(FundingSource source, BankingProvider provider) {
        if (source.getType() != FundingType.BANK) {
            throw FundingFailure.invalid("sourceId", "Chức năng chỉ áp dụng cho tài khoản ngân hàng phù hợp.");
        }
        if (!source.isActive()) {
            throw conflict("UC41_SOURCE_INACTIVE", "Tài khoản ngân hàng đang ngừng hoạt động. Vui lòng kích hoạt lại tài khoản trước khi thiết lập.");
        }
        var result = eligibility(source, provider);
        if (result == BankingProvider.Eligibility.UNAVAILABLE) throw unavailable();
        if (result != BankingProvider.Eligibility.SUPPORTED) throw conflict("UC41_" + result, eligibilityReason(result));
    }

    private static void requireUsable(AutomaticPaymentConnection connection, BankingProvider provider) {
        if (!matches(connection, provider)) throw unavailable();
        if (connection.getState() == REVOCATION_PENDING
                || connection.getState() == AutomaticPaymentConnection.State.RELINK_REQUIRED) throw staleConnection();
    }

    private boolean revoke(Snapshot reservation, BankingProvider provider) {
        if (!reservation.providerMatches() || !(provider instanceof BankingProvider.Cleanup cleanup)) return false;
        try {
            return cleanup.revoke(reservation.externalId());
        } catch (RuntimeException failure) {
            log.warn("UC41 revocation pending: connectionId={}, failure={}", reservation.id(), failure.getClass().getSimpleName());
            return false;
        }
    }

    private static boolean matches(AutomaticPaymentConnection connection, BankingProvider provider) {
        return provider != null && connection.getProvider().equals(provider.name()) && connection.getMode().equals(provider.mode());
    }

    private MockBankingProvider mockProvider() {
        if (providers.getIfAvailable() instanceof MockBankingProvider mock) return mock;
        throw unavailable();
    }

    private boolean providerHealthy(BankingProvider provider, String externalId) {
        try {
            return provider.check(externalId) == BankingProvider.Check.HEALTHY;
        } catch (RuntimeException failure) {
            log.warn("UC41 provider check failed: provider={}, failure={}", provider.name(), failure.getClass().getSimpleName());
            return false;
        }
    }

    private void abandon(AutomaticPaymentSession reservation, BankingProvider provider) {
        try {
            transaction.executeWithoutResult(tx -> {
                sources.lock(reservation.getHostId(), reservation.getSourceId()).orElseThrow(FundingFailure::missing);
                repository.pendingSession(reservation.getSourceId())
                        .filter(session -> reservation.getId().equals(session.getId()))
                        .ifPresent(session -> session.transition(CLEANUP_PENDING));
            });
            finishCleanup(reservation, provider);
        } catch (RuntimeException failure) {
            log.warn("UC41 setup requires recovery: sessionId={}, failure={}", reservation.getId(), failure.getClass().getSimpleName());
        }
    }

    private void finishCleanup(AutomaticPaymentSession reservation, BankingProvider provider) {
        if (!(provider instanceof BankingProvider.Cleanup cleanup) || !reservation.getProvider().equals(provider.name())
                || !reservation.getMode().equals(provider.mode())) return;
        try {
            if (!cleanup.abandon(reservation.getId())) return;
        } catch (RuntimeException failure) {
            log.warn("UC41 setup cleanup pending: sessionId={}, failure={}", reservation.getId(), failure.getClass().getSimpleName());
            return;
        }
        transaction.executeWithoutResult(tx -> {
            sources.lock(reservation.getHostId(), reservation.getSourceId()).orElseThrow(FundingFailure::missing);
            repository.pendingSession(reservation.getSourceId())
                    .filter(session -> reservation.getId().equals(session.getId()) && session.getState() == CLEANUP_PENDING)
                    .ifPresent(session -> session.transition(AutomaticPaymentSession.State.CLOSED));
        });
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static void confirm(boolean confirmed) {
        if (!confirmed) throw FundingFailure.invalid("confirmed", "Vui lòng xác nhận thao tác.");
    }

    private static FundingFailure invalidSession(UUID sourceId, UUID sessionId) {
        log.warn("UC41 rejected setup result: sourceId={}, sessionId={}", sourceId, sessionId);
        return conflict("UC41_INVALID_SESSION", "Phiên liên kết không hợp lệ hoặc đã hết hạn.");
    }

    private static FundingFailure duplicateLink() {
        return conflict("UC41_DUPLICATE_LINK", "Tài khoản hoặc kênh kết nối đã được sử dụng. Vui lòng kiểm tra kết nối hoặc liên hệ hỗ trợ.");
    }

    private static FundingFailure staleConnection() {
        return conflict("UC41_CONNECTION_CHANGED", "Kết nối đã thay đổi. Vui lòng tải lại thông tin kết nối.");
    }

    private static FundingFailure unavailable() {
        return new FundingFailure(HttpStatus.SERVICE_UNAVAILABLE, "UC41_PROVIDER_UNAVAILABLE", UNAVAILABLE);
    }

    private static FundingFailure conflict(String code, String message) {
        return FundingFailure.conflict(code, message);
    }

    private static boolean violated(Throwable failure, String constraint) {
        for (var cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && constraint.equals(violation.getConstraintName())) return true;
        }
        return false;
    }

    private static String hash(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private record Reservation(AutomaticPaymentSession session, BankingProvider.Account account) {}
    private record Claim(AutomaticPaymentSession session, BankingProvider.Account account, FundingFailure rejection) {}
    private record Snapshot(UUID id, long version, long sourceVersion, String externalId, boolean providerMatches) {}
}
