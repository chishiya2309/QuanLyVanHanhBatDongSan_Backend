package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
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

    private enum DepositOperation {
        DEPOSIT_RECEIPT("DEPOSIT_RECEIPT", false),
        RENTAL_RECEIPT("DEPOSIT_RECEIPT", false),
        SETTLEMENT_REFUND("DEPOSIT_REFUND", true),
        CANCELLED_DEPOSIT_REFUND("DEPOSIT_REFUND", true);

        final String origin;
        final boolean refund;

        DepositOperation(String origin, boolean refund) {
            this.origin = origin;
            this.refund = refund;
        }
    }

    @Override
    public UUID receiveDeposit(String key, UUID depositId, Payment request) {
        return confirmDeposit(key, depositId, request, DepositOperation.DEPOSIT_RECEIPT);
    }

    @Override
    public UUID receiveRentalDeposit(String key, UUID rentalContractId, Payment request) {
        return confirmDeposit(key, rentalContractId, request, DepositOperation.RENTAL_RECEIPT);
    }

    @Override
    public UUID refundDeposit(String key, UUID settlementId, Payment request) {
        return confirmDeposit(key, settlementId, request, DepositOperation.SETTLEMENT_REFUND);
    }

    @Override
    public UUID refundCancelledDeposit(String key, UUID depositId, Payment request) {
        return confirmDeposit(key, depositId, request, DepositOperation.CANCELLED_DEPOSIT_REFUND);
    }

    private UUID confirmDeposit(String key, UUID id, Payment request, DepositOperation op) {
        return confirm(key, op.name(), List.of(id, request), actor -> {
            if (request.occurredAt().isAfter(actor.now())) {
                throw new BadRequestException("Thời điểm giao dịch không hợp lệ (không được nằm trong tương lai).");
            }
            var target = switch (op) {
                case DEPOSIT_RECEIPT, CANCELLED_DEPOSIT_REFUND -> writer.depositTarget(actor.host(), id);
                case RENTAL_RECEIPT -> writer.rentalDepositTarget(actor.host(), id);
                case SETTLEMENT_REFUND -> writer.settlementTarget(actor.host(), id);
            };
            validateDepositTargetStatus(op, target);

            BigDecimal amount = BigDecimal.valueOf(request.amount());
            BigDecimal limit = computeDepositLimit(actor.host(), id, op, target);
            BigDecimal alreadyConfirmed = switch (op) {
                case DEPOSIT_RECEIPT -> writer.confirmedByOrigin(actor.host(), "deposit_id", id, "DEPOSIT_RECEIPT");
                case RENTAL_RECEIPT -> writer.confirmedByOrigin(actor.host(), "rental_contract_id", id, "DEPOSIT_RECEIPT");
                case SETTLEMENT_REFUND -> writer.confirmedByOrigin(actor.host(), "settlement_id", id, "DEPOSIT_REFUND");
                case CANCELLED_DEPOSIT_REFUND -> writer.confirmedByOrigin(actor.host(), "deposit_id", id, "DEPOSIT_REFUND");
            };
            if (alreadyConfirmed.add(amount).compareTo(limit) > 0) {
                throw new ConflictException(op.refund
                        ? "Tổng thực hoàn vượt số tiền phải hoàn."
                        : "Tổng thực nhận vượt số tiền cọc yêu cầu.");
            }

            var source = lockSource(actor, request.sourceId(), false);
            validateMethodMatchesSource(request.method(), source);
            var scope = property(actor, null, null, target.roomId());
            var classification = writer.depositCategory(op.origin);
            var links = switch (op) {
                case DEPOSIT_RECEIPT, CANCELLED_DEPOSIT_REFUND -> new Links(id, null, null, null, null, null, null);
                case RENTAL_RECEIPT -> new Links(null, id, null, null, null, null, null);
                case SETTLEMENT_REFUND -> new Links(null, null, id, null, null, null, null);
            };
            String note = formatDepositNote(op, target, request.note());
            UUID entryId = insert(actor, source, request.amount(), classification,
                    request.occurredAt(), request.method().name(), scope, links, note);

            if (op == DepositOperation.SETTLEMENT_REFUND && alreadyConfirmed.add(amount).compareTo(limit) == 0) {
                writer.markSettlementSettled(actor.host(), id);
            }
            return entryId;
        });
    }

    private static void validateDepositTargetStatus(DepositOperation op, CashLedgerWriteRepository.DepositTarget target) {
        switch (op) {
            case DEPOSIT_RECEIPT -> {
                if ("CANCELLED".equals(target.status())) {
                    throw new ConflictException("Hợp đồng đặt cọc đã bị hủy, không thể nhận cọc.");
                }
            }
            case RENTAL_RECEIPT -> {
                if ("CANCELLED".equals(target.status()) || "TERMINATED".equals(target.status())) {
                    throw new ConflictException("Hợp đồng thuê không ở trạng thái hợp lệ để nhận cọc.");
                }
            }
            case CANCELLED_DEPOSIT_REFUND -> {
                if (!"CANCELLED".equals(target.status())) {
                    throw new ConflictException("Chỉ được hoàn cọc khi hợp đồng đặt cọc đã hủy.");
                }
            }
            case SETTLEMENT_REFUND -> {
                if (target.limit() == null || target.limit().compareTo(BigDecimal.ZERO) <= 0) {
                    throw new ConflictException("Biên bản thanh lý không có khoản tiền cọc phải hoàn trả.");
                }
            }
        }
    }

    private BigDecimal computeDepositLimit(UUID host, UUID id, DepositOperation op,
                                           CashLedgerWriteRepository.DepositTarget target) {
        if (op == DepositOperation.CANCELLED_DEPOSIT_REFUND) {
            return writer.confirmedByOrigin(host, "deposit_id", id, "DEPOSIT_RECEIPT");
        }
        return target.limit() != null ? target.limit() : BigDecimal.ZERO;
    }

    private static void validateMethodMatchesSource(Method method, FundingSource source) {
        boolean mismatch = (method == Method.CASH && source.getType() != FundingType.CASH)
                || ((method == Method.BANK_TRANSFER || method == Method.PAYOS) && source.getType() != FundingType.BANK);
        if (mismatch) {
            throw new BadRequestException("Phương thức thanh toán không khớp với loại nguồn tiền đã chọn.");
        }
    }

    private static String formatDepositNote(DepositOperation op, CashLedgerWriteRepository.DepositTarget target, String userNote) {
        String action = switch (op) {
            case DEPOSIT_RECEIPT -> "Thu tiền cọc HĐ đặt cọc";
            case RENTAL_RECEIPT -> "Thu tiền cọc HĐ thuê";
            case SETTLEMENT_REFUND -> "Hoàn trả tiền cọc thanh lý HĐ";
            case CANCELLED_DEPOSIT_REFUND -> "Hoàn trả tiền cọc hủy HĐ đặt cọc";
        };
        StringBuilder sb = new StringBuilder(action);
        if (target.contractNumber() != null && !target.contractNumber().isBlank()) {
            sb.append(' ').append(target.contractNumber());
        }
        if (target.roomName() != null && !target.roomName().isBlank()) {
            sb.append(" - Phòng ").append(target.roomName());
        }
        if (userNote != null && !userNote.isBlank()) {
            sb.append(": ").append(userNote.trim());
        }
        String result = sb.toString();
        return result.length() > 500 ? result.substring(0, 500) : result;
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
                boolean isRefund = "DEPOSIT_REFUND".equals(original.getOrigin());
                BigDecimal limit = isRefund
                        ? writer.confirmedByOrigin(actor.host(), "deposit_id", original.getDepositId(), "DEPOSIT_RECEIPT")
                        : writer.depositTarget(actor.host(), original.getDepositId()).limit();
                BigDecimal confirmed = writer.confirmedByOrigin(actor.host(), "deposit_id", original.getDepositId(), original.getOrigin());
                if (confirmed.add(difference(request, original)).compareTo(limit) > 0) {
                    throw new ConflictException(isRefund ? "Tổng thực hoàn vượt số tiền cọc đã nhận." : "Tổng thực nhận vượt số tiền cọc yêu cầu.");
                }
            } else if (original.getRentalContractId() != null) {
                var target = writer.rentalDepositTarget(actor.host(), original.getRentalContractId());
                BigDecimal confirmed = writer.confirmedByOrigin(actor.host(), "rental_contract_id", original.getRentalContractId(), "DEPOSIT_RECEIPT");
                if (confirmed.add(difference(request, original)).compareTo(target.limit()) > 0) {
                    throw new ConflictException("Tổng thực nhận vượt số tiền cọc yêu cầu.");
                }
            } else if (original.getSettlementId() != null) {
                var target = writer.settlementTarget(actor.host(), original.getSettlementId());
                checkLimit(actor, original.getSettlementId(), true, target.limit(), difference(request, original));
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
        var links = new Links(original.getDepositId(), original.getRentalContractId(), original.getSettlementId(),
                transfer, original.getId(),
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

