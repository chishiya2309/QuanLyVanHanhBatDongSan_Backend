package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentConnection;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentSession;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentWindow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutomaticPaymentService.Status;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BankingProvider.Eligibility;

import java.time.*;
import java.util.*;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BankHubSandbox.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentSession.State.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentConnection.State.*;

@Service
@Slf4j
@ConditionalOnProperty(name = "app.uc41.bankhub.enabled", havingValue = "true")
public class BankHubSandboxService {
    private final BankHubSandbox bank;
    private final BankHubSandboxStore store;
    private final FundingSourceRepository sources;
    private final AutomaticPaymentRepository payments;
    private final FundingAccess access;
    private final AuthSessionRepository auth;
    private final TransactionTemplate tx;
    private final Clock clock;

    public BankHubSandboxService(BankHubSandbox bank, BankHubSandboxStore store, FundingSourceRepository sources,
                                 AutomaticPaymentRepository payments, FundingAccess access, AuthSessionRepository auth,
                                 PlatformTransactionManager transactions, Clock clock) {
        this.bank = bank;
        this.store = store;
        this.sources = sources;
        this.payments = payments;
        this.access = access;
        this.auth = auth;
        this.clock = clock;
        tx = new TransactionTemplate(transactions);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public Status get(UUID sourceId, String type) {
        UUID host = access.requireHost();
        var company = store.company(host);
        var source = sources.findByIdAndHostId(sourceId, host).orElseThrow(FundingFailure::missing);
        boolean ready = source.getType() == FundingType.BANK && source.isActive() && ready(company);
        return tx.execute(t -> view(source(host, sourceId), type, ready && Objects.equals(company, store.company(host))));
    }

    public Object start(UUID sourceId, String type, boolean confirmed, boolean unlink) {
        if (!confirmed) throw FundingFailure.invalid("confirmed", "Vui lòng xác nhận thao tác.");
        var identity = access.requireHostIdentity();
        var host = identity.principal().hostId();
        var company = store.company(host);
        var snapshot = tx.execute(t -> {
            var source = source(host, sourceId);
            if (!unlink && (!source.isActive() || source.getType() != FundingType.BANK))
                throw conflict("UC41_SOURCE_INACTIVE", "Chỉ có thể thiết lập cho nguồn tiền ngân hàng đang hoạt động.");
            return snapshot(source);
        });
        if (company == null || (!unlink && !ready(company))) throw unavailable();
        if (unlink && (snapshot.current() == null || !MODE.equals(snapshot.current().getMode())))
            throw conflict("UC41_NOT_CONFIGURED", "Nguồn tiền chưa có liên kết Bank Hub Sandbox.");
        var prior = snapshot.latest();
        var previousSetup = prior == null ? null : payments.session(prior.getSetupSessionId())
                .filter(s -> company.equals(s.getBankhubCompanyXid())).orElseThrow(BankHubSandboxService::unavailable);
        String selectedType = type == null && previousSetup != null ? previousSetup.getBankhubAccountType() : type;
        if (!unlink && eligibility(snapshot.bank(), selectedType, true) != Eligibility.SUPPORTED)
            throw conflict("UC41_ACCOUNT_UNSUPPORTED", "Vui lòng chọn loại tài khoản được Bank Hub Sandbox hỗ trợ.");
        UUID priorAccount = prior == null ? null : UUID.fromString(prior.getExternalId());
        Account distant = priorAccount == null || unlink ? null : remoteAccount(priorAccount);
        if (distant != null && !company.equals(distant.company())) throw unavailable();
        if (!unlink && snapshot.current() != null && MODE.equals(snapshot.current().getMode())
                && snapshot.current().getState() != REVOCATION_PENDING && snapshot.current().getState() != RELINK_REQUIRED
                && matchesAccount(snapshot, distant, company)
                && distant.active()) return check(sourceId, false);
        String purpose = unlink ? UNLINK : distant != null && !distant.active() && matchesAccount(snapshot, distant, company)
                && prior != null && "INACTIVATED".equals(prior.getBankhubOutcome()) ? REACTIVATE : LINK;
        UUID target = UNLINK.equals(purpose) ? UUID.fromString(snapshot.current().getExternalId())
                : REACTIVATE.equals(purpose) ? priorAccount : null;

        var expired = tx.execute(t -> {
            source(host, sourceId);
            return payments.pendingSession(sourceId).filter(s -> !s.getExpiresAt().isAfter(clock.instant())).orElse(null);
        });
        if (expired != null) {
            if (expired.getBankhubTokenXid() != null) revoke(expired.getBankhubTokenXid());
            tx.executeWithoutResult(t -> {
                source(host, sourceId);
                payments.session(expired.getId()).filter(s -> !s.getExpiresAt().isAfter(clock.instant()))
                        .filter(s -> s.getState() != COMPLETED).ifPresent(s -> s.transition(AutomaticPaymentSession.State.CLOSED));
            });
        }

        var id = UUID.randomUUID();
        tx.executeWithoutResult(t -> {
            var source = source(host, sourceId);
            access.requireHost();
            assertSnapshot(snapshot, source, company, host);
            if (payments.pendingSession(sourceId).isPresent())
                throw conflict("UC41_SESSION_IN_PROGRESS", "Đã có phiên Bank Hub đang xử lý.");
            var current = payments.current(sourceId).orElse(null);
            if (unlink) {
                current.requestRevocation();
                payments.closeWindow(current.getId(), now());
            } else if (current != null && current.getState() == REVOCATION_PENDING) {
                throw conflict("UC41_UNLINK_REQUIRED", "Vui lòng hoàn tất hủy liên kết.");
            }
            var reservation = new AutomaticPaymentSession(id, source, host, PROVIDER, MODE, "BANKHUB",
                    clock.instant().plus(Duration.ofHours(1)));
            reservation.bankHubRequest(company, purpose, selectedType, target, identity.sessionId(), identity.principal().accountId());
            payments.persist(reservation);
        });

        Link link;
        try {
            link = bank.create(company, purpose, target);
        } catch (RuntimeException failure) {
            if (failure instanceof RestClientResponseException response && response.getStatusCode().is4xxClientError()) {
                tx.executeWithoutResult(t -> {
                    source(host, sourceId);
                    payments.session(id).filter(s -> s.getState() != COMPLETED)
                            .ifPresent(s -> s.transition(AutomaticPaymentSession.State.CLOSED));
                });
                throw unavailable();
            }
            log.warn("Bank Hub create outcome uncertain: sessionId={}, type={}", id, failure.getClass().getSimpleName());
            throw unavailable();
        }
        try {
            boolean open = tx.execute(t -> {
                source(host, sourceId);
                var s = payments.session(id).orElseThrow();
                s.bankHubLink(link.xid(), link.expiresAt());
                return s.getState() == OPEN;
            });
            if (!open) {
                revoke(link.xid());
                tx.executeWithoutResult(t -> {
                    source(host, sourceId);
                    payments.session(id).filter(s -> s.getState() == CANCEL_REQUESTED)
                            .ifPresent(s -> s.transition(AutomaticPaymentSession.State.CLOSED));
                });
                throw conflict("UC41_INVALID_SESSION", "Phiên đã bị hủy.");
            }
        } catch (RuntimeException e) {
            try { bank.revoke(link.xid()); } catch (RuntimeException ignored) {
                log.warn("Bank Hub link cleanup needs review: sessionId={}", id);
            }
            throw e;
        }
        return new HostedSetup(id, link.url(), link.expiresAt(), purpose, PROVIDER, MODE);
    }

    public Status cancel(UUID sourceId, UUID id) {
        UUID host = access.requireHost();
        var session = tx.execute(t -> {
            source(host, sourceId);
            var s = payments.pendingSession(sourceId).filter(candidate -> candidate.getId().equals(id)
                    && MODE.equals(candidate.getMode())).orElseThrow(() -> conflict("UC41_INVALID_SESSION", "Phiên không hợp lệ."));
            s.transition(CANCEL_REQUESTED);
            return s;
        });
        if (session.getBankhubTokenXid() != null) {
            revoke(session.getBankhubTokenXid());
            tx.executeWithoutResult(t -> {
                source(host, sourceId);
                payments.session(id).filter(s -> s.getState() == CANCEL_REQUESTED)
                        .ifPresent(s -> s.transition(AutomaticPaymentSession.State.CLOSED));
            });
        }
        return get(sourceId, session.getBankhubAccountType());
    }

    public Status pause(UUID sourceId, boolean confirmed) {
        if (!confirmed) throw FundingFailure.invalid("confirmed", "Vui lòng xác nhận tạm dừng.");
        UUID host = access.requireHost();
        boolean ready = ready(store.company(host));
        return tx.execute(t -> {
            var source = source(host, sourceId);
            var link = bankHubConnection(sourceId);
            if (link.getState() == REVOCATION_PENDING) throw unavailable();
            link.changeEnabled(false);
            payments.closeWindow(link.getId(), now());
            return view(source, null, ready);
        });
    }

    public Status check(UUID sourceId, boolean resume) {
        UUID host = access.requireHost();
        UUID company = store.company(host);
        var snapshot = tx.execute(t -> snapshot(source(host, sourceId)));
        var link = snapshot.current();
        if (link == null || !MODE.equals(link.getMode()) || link.getState() == REVOCATION_PENDING)
            throw conflict("UC41_NOT_CONFIGURED", "Chưa có kết nối Bank Hub khả dụng.");
        if (payments.session(link.getSetupSessionId()).filter(s -> Objects.equals(company, s.getBankhubCompanyXid())).isEmpty())
            throw unavailable();
        boolean ready = ready(company);
        var account = ready ? remoteAccount(UUID.fromString(link.getExternalId())) : null;
        boolean healthy = matchesAccount(snapshot, account, company) && account.active() && account.connected();
        var result = tx.execute(t -> {
            var source = source(host, sourceId);
            access.requireHost();
            assertSnapshot(snapshot, source, company, host);
            var current = bankHubConnection(sourceId);
            boolean usable = healthy && source.isActive() && current.getState() != RELINK_REQUIRED;
            boolean alreadyOpen = current.isEnabled() && current.getState() == HEALTHY;
            if (current.getState() != RELINK_REQUIRED) current.checked(usable, now());
            if (!usable) payments.closeWindow(current.getId(), now());
            else if (resume || current.isEnabled()) {
                current.changeEnabled(true);
                if (!alreadyOpen) payments.persist(new AutomaticPaymentWindow(current.getId(), now()));
            }
            return view(source, null, ready);
        });
        if (resume && !"HEALTHY".equals(result.state())) throw conflict("UC41_RESUME_FAILED", "Vui lòng khắc phục kết nối trước.");
        return result;
    }

    public void receive(BankHubSandboxStore.Webhook event) { store.receive(event); }

    @Scheduled(fixedDelay = 3000, initialDelayString = "${app.uc41.bankhub.webhook-initial-delay-ms:3000}")
    public void processWebhooks() {
        for (var event : store.pending()) {
            try {
                process(event);
            } catch (RuntimeException failure) {
                log.warn("Bank Hub webhook deferred: xid={}, type={}", event.xid(), failure.getClass().getSimpleName());
                store.defer(event.xid());
            }
        }
    }

    private void process(BankHubSandboxStore.Webhook event) {
        var session = payments.byBankHubToken(event.token()).orElse(null);
        if (session == null) { store.defer(event.xid()); return; }
        if (event.account() != null && session.getBankhubAccountXid() != null
                && !event.account().equals(session.getBankhubAccountXid())) {
            store.finish(event.xid(), "ACCOUNT_MISMATCH");
            return;
        }
        boolean linked = (LINK.equals(session.getBankhubPurpose()) && "BANK_ACCOUNT_LINKED".equals(event.type()))
                || (REACTIVATE.equals(session.getBankhubPurpose()) && "BANK_ACCOUNT_REACTIVATED".equals(event.type()));
        boolean unlinked = UNLINK.equals(session.getBankhubPurpose())
                && Set.of("BANK_ACCOUNT_UNLINKED", "BANK_ACCOUNT_INACTIVATED").contains(event.type());
        if (!linked && !unlinked && !Set.of("LINK_TOKEN_EXPIRED", "LINK_TOKEN_REVOKED", "LINK_SESSION_EXPIRED",
                "LINK_SESSION_FAILED", "LINK_SESSION_ABANDONED").contains(event.type())) {
            store.finish(event.xid(), "IGNORED");
            return;
        }
        Account account = linked && event.account() != null ? bank.account(event.account()) : null;
        if (linked && (account == null || !account.active() || !account.connected() || !ready(session.getBankhubCompanyXid()))) {
            store.defer(event.xid());
            return;
        }
        var repair = tx.execute(t -> apply(event, session, account, linked, unlinked));
        if (repair != null) importHistory(repair);
    }

    private Recovery apply(BankHubSandboxStore.Webhook event, AutomaticPaymentSession snapshot, Account account,
                           boolean linked, boolean unlinked) {
        var source = sources.lock(snapshot.getHostId(), snapshot.getSourceId()).orElse(null);
        var session = payments.session(snapshot.getId()).orElseThrow();
        if (session.getState() == COMPLETED) { store.finish(event.xid(), "ALREADY_COMPLETED"); return null; }
        if (source == null || session.getState() != OPEN || !session.getExpiresAt().isAfter(clock.instant())
                || !event.time().isBefore(session.getExpiresAt())
                || !Objects.equals(store.company(snapshot.getHostId()), session.getBankhubCompanyXid())) {
            store.finish(event.xid(), "REVIEW_REQUIRED");
            return null;
        }
        var current = payments.current(source.getId()).orElse(null);
        if (unlinked && current != null && current.getState() == REVOCATION_PENDING
                && event.account() != null && event.account().toString().equals(current.getExternalId())) {
            current.bankHubUnlinked("BANK_ACCOUNT_INACTIVATED".equals(event.type()) ? "INACTIVATED" : "UNLINKED", now());
        } else if (linked) {
            boolean authorized = auth.findValidHostId(session.getBankhubAuthSessionId(), session.getBankhubActorId(),
                    clock.instant()).filter(session.getHostId()::equals).isPresent();
            if (!authorized || !source.isActive() || source.getVersion() != session.getSourceVersion()
                    || !matchesAccount(snapshot(source), account, session.getBankhubCompanyXid())
                    || !Objects.equals(session.getBankhubAccountType(), event.accountType())
                    || (current != null && current.getState() == REVOCATION_PENDING)
                    || payments.externalIdInUse(PROVIDER, MODE, account.xid().toString(), source.getId())) {
                session.transition(AutomaticPaymentSession.State.CLOSED);
                store.finish(event.xid(), "REVIEW_REQUIRED");
                return null;
            }
            var previous = payments.latestBankHub(source.getId()).orElse(null);
            boolean enabled = (current == null || !MODE.equals(current.getMode()) || current.isEnabled())
                    && !REACTIVATE.equals(session.getBankhubPurpose());
            if (current != null) {
                payments.closeWindow(current.getId(), now());
                current.close(now());
                payments.flush();
            }
            var link = new AutomaticPaymentConnection(session, account.xid().toString(), enabled, now());
            payments.persist(link);
            if (enabled) payments.persist(new AutomaticPaymentWindow(link.getId(), now()));
            session.transition(COMPLETED);
            store.finish(event.xid(), "APPLIED");
            if (previous == null || !previous.getExternalId().equals(account.xid().toString())) return null;
            store.historyReview(source.getId());
            return new Recovery(source.getId(), session.getHostId(), account.xid(), account.company(), previous.getCheckedAt(), now());
        } else if (unlinked) {
            store.finish(event.xid(), "REVIEW_REQUIRED");
            return null;
        }
        session.transition(unlinked ? COMPLETED : AutomaticPaymentSession.State.CLOSED);
        store.finish(event.xid(), "APPLIED");
        return null;
    }

    public void ipn(BankHubSandboxStore.Transfer event) {
        tx.executeWithoutResult(t -> {
            var link = payments.currentBankHub(event.account()).orElseThrow(() -> FundingFailure.invalid("bank_account_xid", "Tài khoản Sandbox chưa được xác minh."));
            var session = payments.session(link.getSetupSessionId()).orElseThrow();
            var source = source(session.getHostId(), link.getSourceId());
            var current = payments.current(source.getId()).orElse(null);
            if (current == null || !current.getId().equals(link.getId()) || current.getState() == RELINK_REQUIRED
                    || !Objects.equals(session.getBankhubCompanyXid(), store.company(session.getHostId()))
                    || !source.getBankDetails().getAccountNumber().equals(event.number()))
                throw FundingFailure.invalid("bank_account_xid", "Tài khoản Sandbox không khớp.");
            record(event, source.getId());
        });
    }

    private void record(BankHubSandboxStore.Transfer event, UUID source) {
        boolean trusted = event.time() != null && !event.time().isAfter(clock.instant());
        var decision = !"credit".equals(event.direction()) ? "IGNORED_DEBIT"
                : trusted && payments.wasBankHubEnabled(source, event.account(), event.time())
                ? "ELIGIBLE_FOR_RECONCILIATION" : "MANUAL_REVIEW";
        store.receive(event, source, decision);
    }

    private void importHistory(Recovery recovery) {
        if (recovery.from() == null) return;
        try {
            for (int page = 1; page <= 10; page++) {
                var result = bank.transactions(recovery.company(), recovery.account(),
                        recovery.from().atOffset(ZoneOffset.UTC).toLocalDate().minusDays(1),
                        recovery.to().atOffset(ZoneOffset.UTC).toLocalDate().plusDays(1), page);
                for (JsonNode row : result.path("data")) {
                    if (!recovery.company().toString().equals(row.path("company_xid").asText())
                            || !recovery.account().toString().equals(row.path("bank_account_xid").asText())) continue;
                    var event = transfer(row);
                    if (event.time() != null && (event.time().isBefore(recovery.from()) || !event.time().isBefore(recovery.to()))) continue;
                    tx.executeWithoutResult(t -> {
                        var source = source(recovery.host(), recovery.source());
                        if (Objects.equals(store.company(recovery.host()), recovery.company())
                                && source.getBankDetails().getAccountNumber().equals(event.number())) record(event, recovery.source());
                    });
                }
                if (!result.path("meta").path("has_more").asBoolean(false)) {
                    store.historyRecovered(recovery.source());
                    return;
                }
            }
            store.historyReview(recovery.source());
        } catch (RuntimeException failure) {
            store.historyReview(recovery.source());
            log.warn("Bank Hub Sandbox history needs review: sourceId={}", recovery.source());
        }
    }

    public BankHubSandboxStore.Transfer transfer(JsonNode body) {
        UUID account = UUID.fromString(required(body, "bank_account_xid", 36));
        String id = required(body, "transaction_id", 100);
        String number = required(body, "account_number", 25);
        String direction = required(body, "transfer_type", 6);
        var amount = body.path("amount");
        if (!Set.of("credit", "debit").contains(direction) || !amount.isNumber() || amount.decimalValue().signum() < 0
                || amount.decimalValue().precision() > 30 || Math.abs((long) amount.decimalValue().scale()) > 12)
            throw FundingFailure.invalid("amount", "Dữ liệu giao dịch Sandbox không hợp lệ.");
        String code = body.path("payment_code").asText(null);
        if (code != null && code.length() > 255) code = null;
        return new BankHubSandboxStore.Transfer(account, id, number, bank.transactionTime(body.path("transaction_date").asText(null)),
                direction, amount.decimalValue(), code);
    }

    private Status view(FundingSource source, String type, boolean ready) {
        var current = payments.current(source.getId()).filter(c -> MODE.equals(c.getMode())).orElse(null);
        var latest = payments.latestBankHub(source.getId()).orElse(null);
        var session = payments.pendingSession(source.getId()).filter(s -> MODE.equals(s.getMode())).orElse(null);
        var setup = latest != null ? payments.session(latest.getSetupSessionId()).orElseThrow() : null;
        if (type == null && setup != null) type = setup.getBankhubAccountType();
        var eligibility = source.getType() != FundingType.BANK ? Eligibility.UNSUPPORTED
                : eligibility(source.getBankDetails().getBankCode(), type, ready && source.isActive());
        var actions = new ArrayList<String>();
        boolean expired = session != null && !session.getExpiresAt().isAfter(clock.instant());
        if (session != null && !expired) actions.add("CANCEL_SESSION");
        String state = current == null ? latest == null ? "NOT_CONFIGURED" : Objects.toString(latest.getBankhubOutcome(), "NOT_CONFIGURED")
                : current.getState().name();
        if (session == null || expired) {
            if (current == null && eligibility == Eligibility.SUPPORTED) actions.add(latest == null ? "SETUP" : "REPAIR");
            if (current != null && current.getState() == REVOCATION_PENDING) actions.add("UNLINK");
            else if (current != null) {
                actions.add("UNLINK");
                if (current.getState() != RELINK_REQUIRED) actions.add("CHECK");
                if (current.isEnabled()) actions.add("PAUSE");
                if (eligibility == Eligibility.SUPPORTED) {
                    if (!current.isEnabled() && current.getState() != RELINK_REQUIRED) actions.add("RESUME");
                    if (current.getState() != HEALTHY) actions.add("REPAIR");
                }
            }
        }
        String reason = switch (eligibility) {
            case UNKNOWN -> "Chọn loại tài khoản để kiểm tra khả năng kết nối.";
            case UNSUPPORTED -> "Ngân hàng hoặc loại tài khoản chưa được hỗ trợ trên Sandbox.";
            case UNAVAILABLE -> source.isActive() ? "Bank Hub Sandbox chưa khả dụng cho Host này." : "Nguồn tiền đang ngừng hoạt động.";
            default -> null;
        };
        if (current != null && current.getState() == REVOCATION_PENDING) reason = "Đã ngừng xác nhận tự động. Đang chờ Bank Hub xử lý hủy liên kết.";
        if (store.needsReview(source.getId())) reason = "Có kết quả Bank Hub hoặc lịch sử giao dịch cần kiểm tra thủ công.";
        return new Status(source.getId(), current == null ? null : current.getId(), PROVIDER, MODE, state,
                current != null && current.isEnabled(), eligibility, reason,
                "Bạn vẫn có thể chuyển khoản, dùng VietQR và xác nhận thủ công.",
                current == null ? null : current.getConnectedAt(), current == null ? null : current.getCheckedAt(),
                session == null ? null : session.getId(), session == null ? null : expired ? "EXPIRED" : session.getState().name(),
                null, List.copyOf(actions));
    }

    private Eligibility eligibility(String bankCode, String type, boolean ready) {
        if (!ready) return Eligibility.UNAVAILABLE;
        if (type == null || type.isBlank()) return Eligibility.UNKNOWN;
        return ACCOUNT_TYPES.contains(type) && bank.supports(bankCode, type) ? Eligibility.SUPPORTED : Eligibility.UNSUPPORTED;
    }

    private FundingSource source(UUID host, UUID id) {
        return sources.lock(host, id).orElseThrow(FundingFailure::missing);
    }

    private Snapshot snapshot(FundingSource source) {
        var details = source.getBankDetails();
        return new Snapshot(source.getVersion(), details == null ? null : details.getBankCode(),
                details == null ? null : details.getAccountNumber(), payments.current(source.getId()).orElse(null),
                payments.latestBankHub(source.getId()).orElse(null));
    }

    private void assertSnapshot(Snapshot before, FundingSource source, UUID company, UUID host) {
        var current = payments.current(source.getId()).orElse(null);
        var previous = before.current();
        if (source.getVersion() != before.version() || !Objects.equals(company, store.company(host))
                || (previous == null ? current != null : current == null || !previous.getId().equals(current.getId())
                || previous.getVersion() != current.getVersion())) throw FundingFailure.stale();
    }

    private AutomaticPaymentConnection bankHubConnection(UUID source) {
        return payments.current(source).filter(c -> MODE.equals(c.getMode()))
                .orElseThrow(() -> conflict("UC41_NOT_CONFIGURED", "Chưa có kết nối Bank Hub."));
    }

    private boolean ready(UUID company) {
        if (company == null) return false;
        try { return bank.companyReady(company); } catch (RuntimeException e) { return false; }
    }

    private Account remoteAccount(UUID xid) {
        try { return bank.account(xid); } catch (RuntimeException e) { throw unavailable(); }
    }

    private void revoke(UUID token) {
        try { bank.revoke(token); } catch (RuntimeException e) { throw unavailable(); }
    }

    private static boolean matchesAccount(Snapshot source, Account account, UUID company) {
        return account != null && Objects.equals(company, account.company()) && account.bank().equalsIgnoreCase(source.bank())
                && account.number().equals(source.number());
    }

    public static String required(JsonNode body, String name, int length) {
        String value = body.path(name).isString() ? body.path(name).asText() : "";
        if (value.isBlank() || value.length() > length) throw FundingFailure.invalid(name, "Dữ liệu Sandbox không hợp lệ.");
        return value;
    }

    private Instant now() { return clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS); }
    private static FundingFailure conflict(String code, String text) { return FundingFailure.conflict(code, text); }
    private static FundingFailure unavailable() {
        return new FundingFailure(HttpStatus.SERVICE_UNAVAILABLE, "UC41_PROVIDER_UNAVAILABLE", "Bank Hub Sandbox chưa khả dụng. Vui lòng kiểm tra lại.");
    }

    private record Snapshot(long version, String bank, String number, AutomaticPaymentConnection current, AutomaticPaymentConnection latest) {}
    private record Recovery(UUID source, UUID host, UUID account, UUID company, Instant from, Instant to) {}
    public record HostedSetup(UUID sessionId, String hostedLinkUrl, Instant expiresAt, String purpose, String provider, String mode) {}
}
