package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerWriteRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
@Transactional
public class CashLedgerServiceImpl implements CashLedgerService {
    private static final Property UNALLOCATED = new Property(null, null, null);
    private static final Links UNLINKED = new Links(null, null, null, null, null, null);
    private final FundingAccess access;
    private final FundingSourceRepository sources;
    private final CashLedgerRepository ledger;
    private final CashLedgerWriteRepository writer;
    private final Clock clock;
    private final ObjectMapper json;

    private record Actor(UUID host, UUID account, Instant now) {}

    @Override
    public UUID receiveDeposit(String key, UUID depositId, Payment request) {
        return confirmDeposit(key, depositId, request, false);
    }

    @Override
    public UUID refundDeposit(String key, UUID settlementId, Payment request) {
        return confirmDeposit(key, settlementId, request, true);
    }

    private UUID confirmDeposit(String key, UUID id, Payment request, boolean refund) {
        String origin = refund ? "DEPOSIT_REFUND" : "DEPOSIT_RECEIPT";
        return confirm(key, origin, List.of(id, request), actor -> {
            var obligation = refund ? writer.settlement(actor.host(), id) : writer.deposit(actor.host(), id);
            checkLimit(actor, id, refund, obligation.limit(), BigDecimal.valueOf(request.amount()));
            var scope = property(actor, null, null, obligation.roomId());
            var source = lockSource(actor, request.sourceId(), false);
            return insert(actor, source, request.amount(), new Classification(refund ? "OUT" : "IN", origin, origin, false),
                    request.occurredAt(), request.method().name(), scope,
                    new Links(refund ? null : id, refund ? id : null, null, null, null, null), request.note());
        });
    }

    @Override
    public UUID manual(String key, Manual request) {
        return confirm(key, "MANUAL", request, actor -> {
            var classification = writer.category(request.category());
            var property = property(actor, request.areaId(), request.buildingId(), request.roomId());
            var source = lockSource(actor, request.sourceId(), false);
            return insert(actor, source, request.amount(), classification, request.occurredAt(),
                    request.method().name(), property, UNLINKED, request.note());
        });
    }

    @Override
    public UUID transfer(String key, Transfer request) {
        return confirm(key, "INTERNAL_TRANSFER", request, actor -> {
            UUID from = request.fromSourceId();
            UUID to = request.toSourceId();
            if (from.equals(to)) throw new BadRequestException("Hai nguồn điều chuyển phải khác nhau.");
            var locked = lockSources(actor, List.of(from, to), false);
            var link = new Links(null, null, UUID.randomUUID(), null, null, null);
            var id = insert(actor, locked.get(from), request.amount(), transferClassification("OUT"), request.occurredAt(),
                    request.method().name(), UNALLOCATED, link, request.note());
            insert(actor, locked.get(to), request.amount(), transferClassification("IN"), request.occurredAt(),
                    request.method().name(), UNALLOCATED, link, request.note());
            return id;
        });
    }

    @Override
    public UUID correct(String key, UUID entryId, Correction request) {
        return confirm(key, "CORRECTION", List.of(entryId, request), actor -> {
            var reference = writer.find(actor.host(), entryId);
            var originals = reference.getTransferId() == null ? List.of(writer.entry(actor.host(), entryId))
                    : writer.transfer(actor.host(), reference.getTransferId());
            for (var entry : originals) {
                if ("REVERSAL".equals(entry.getCorrectionKind()) || writer.reversed(actor.host(), entry.getId())
                        || (entry.getPayment() != null && !"CONFIRMED".equals(entry.getPayment().getStatus()))) {
                    throw new ConflictException("Giao dịch không còn có thể điều chỉnh.");
                }
            }
            var original = originals.getFirst();
            if (original.getDepositId() != null) {
                var obligation = writer.deposit(actor.host(), original.getDepositId());
                checkLimit(actor, original.getDepositId(), false, obligation.limit(), difference(request, original));
            } else if (original.getSettlementId() != null) {
                var obligation = writer.settlement(actor.host(), original.getSettlementId());
                checkLimit(actor, original.getSettlementId(), true, obligation.limit(), difference(request, original));
            }

            var locked = lockSources(actor, originals.stream().map(e -> e.getSource().getId()).toList(), true);
            UUID reversalTransfer = original.getTransferId() == null ? null : UUID.randomUUID();
            UUID replacementTransfer = original.getTransferId() == null ? null : UUID.randomUUID();
            UUID result = null;
            for (var entry : originals) {
                var source = locked.get(entry.getSource().getId());
                UUID reversal = adjustment(actor, source, entry, entry.getAmount(), true, reversalTransfer, request.reason());
                if (entry.getId().equals(entryId)) result = reversal;
                if (request.replacementAmount() > 0) {
                    adjustment(actor, source, entry, request.replacementAmount(), false, replacementTransfer, request.reason());
                }
            }
            return Objects.requireNonNull(result);
        });
    }

    private static BigDecimal difference(Correction request, CashEntry original) {
        return BigDecimal.valueOf(request.replacementAmount()).subtract(BigDecimal.valueOf(original.getAmount()));
    }

    private UUID adjustment(Actor actor, FundingSource source, CashEntry original, long amount,
                            boolean reversal, UUID transfer, String reason) {
        String direction = original.getDirection();
        if (reversal) direction = "IN".equals(direction) ? "OUT" : "IN";
        var classification = new Classification(direction, original.getOrigin(), original.getCategoryCode(),
                original.isAffectsProfit());
        var property = new Property(original.getAreaId(), original.getBuildingId(), original.getRoomId());
        var links = new Links(original.getDepositId(), original.getSettlementId(), transfer, original.getId(),
                reversal ? "REVERSAL" : "REPLACEMENT",
                original.getPayment() == null ? original.getAdjustedPaymentId() : original.getPayment().getId());
        return insert(actor, source, amount, classification, original.getOccurredAt(), original.getMethod(),
                property, links, reason);
    }

    private void checkLimit(Actor actor, UUID id, boolean refund, BigDecimal limit, BigDecimal change) {
        if (writer.confirmed(actor.host(), id, refund).add(change).compareTo(limit) > 0) {
            throw new ConflictException(refund ? "Tổng thực hoàn vượt số tiền phải hoàn."
                    : "Tổng thực nhận vượt số tiền cọc yêu cầu.");
        }
    }

    private UUID confirm(String key, String operation, Object request, Function<Actor, UUID> action) {
        UUID host = access.requireHost();
        if (key == null || key.isBlank() || key.length() > 128) {
            throw new BadRequestException("Idempotency-Key phải có từ 1 đến 128 ký tự.");
        }
        var identity = (SessionIdentity) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        var actor = new Actor(host, identity.principal().accountId(), clock.instant());
        return writer.confirm(host, operation, key, json.writeValueAsString(request), () -> action.apply(actor));
    }

    private Property property(Actor actor, UUID area, UUID building, UUID room) {
        var scope = ledger.scope(actor.host(), area, building, room);
        return new Property(scope.areaId(), scope.buildingId(), scope.roomId());
    }

    private FundingSource lockSource(Actor actor, UUID id, boolean correction) {
        var source = sources.lock(actor.host(), id)
                .orElseThrow(() -> new ResourceNotFoundException("Nguồn tiền không tồn tại trong phạm vi quản lý."));
        if (!correction && !source.isActive()) throw new BadRequestException("Nguồn tiền đã ngừng hoạt động.");
        return source;
    }

    private Map<UUID, FundingSource> lockSources(Actor actor, List<UUID> ids, boolean correction) {
        var locked = new HashMap<UUID, FundingSource>();
        ids.stream().distinct().sorted().forEach(id -> locked.put(id, lockSource(actor, id, correction)));
        return locked;
    }

    private UUID insert(Actor actor, FundingSource source, long amount, Classification classification,
                        Instant occurredAt, String method, Property property, Links links, String note) {
        if (occurredAt.isAfter(actor.now()) || occurredAt.isBefore(Instant.parse("0001-01-01T00:00:00Z"))) {
            throw new BadRequestException("Thời điểm phát sinh không hợp lệ.");
        }
        return writer.insert(new CashEntry(actor.host(), source, amount, classification, occurredAt,
                actor.now(), actor.account(), method, property, links, note));
    }

    private static Classification transferClassification(String direction) {
        return new Classification(direction, "INTERNAL_TRANSFER", null, false);
    }
}

