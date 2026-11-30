package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;
import java.util.UUID;

@Entity(name="FundingCashEntry")
@Table(name="cash_entries")
@Getter
public class CashEntry extends FinancialRecord {
    @Column(nullable=false,length=10) private String direction;
    @Column(nullable=false,length=30) private String origin;
    @Column(name="affects_profit",nullable=false) private boolean affectsProfit;
    @Column(name="occurred_at",nullable=false) private Instant occurredAt;
    @Column(name="recorded_at",nullable=false) private Instant recordedAt;
    @Column(length=500) private String note;
    @OneToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="payment_id", unique=true, updatable=false)
    private Payment payment;
    @Column(name="category_code", length=40, updatable=false) private String categoryCode;
    @Column(name="area_id", updatable=false) private UUID areaId;
    @Column(name="building_id", updatable=false) private UUID buildingId;
    @Column(name="room_id", updatable=false) private UUID roomId;
    @Column(name = "confirmed_at", updatable = false) private Instant confirmedAt;
    @Column(name = "confirmed_by", updatable = false) private UUID confirmedBy;
    @Column(length = 30, updatable = false) private String method;
    @Column(name = "deposit_id", updatable = false) private UUID depositId;
    @Column(name = "rental_contract_id", updatable = false) private UUID rentalContractId;
    @Column(name = "settlement_id", updatable = false) private UUID settlementId;
    @Column(name = "transfer_id", updatable = false) private UUID transferId;
    @Column(name = "adjusts_id", updatable = false) private UUID adjustsId;
    @Column(name = "adjusted_payment_id", updatable = false) private UUID adjustedPaymentId;
    @Column(name = "correction_kind", length = 12, updatable = false) private String correctionKind;

    protected CashEntry() {}

    public record Classification(String direction, String origin, String category, boolean affectsProfit) {}
    public record Property(UUID areaId, UUID buildingId, UUID roomId) {}
    public record Links(UUID depositId, UUID rentalContractId, UUID settlementId, UUID transferId, UUID adjustsId, String correctionKind, UUID adjustedPaymentId) {
        public Links(UUID depositId, UUID settlementId, UUID transferId, UUID adjustsId, String correctionKind, UUID adjustedPaymentId) {
            this(depositId, null, settlementId, transferId, adjustsId, correctionKind, adjustedPaymentId);
        }
    }

    public CashEntry(UUID host, FundingSource source, long amount, Classification classification,
                     Instant occurredAt, Instant confirmedAt, UUID confirmedBy, String method,
                     Property property, Links links, String note) {
        super(host, source, amount);
        this.direction = classification.direction();
        this.origin = classification.origin();
        this.categoryCode = classification.category();
        this.affectsProfit = classification.affectsProfit();
        this.occurredAt = occurredAt;
        this.recordedAt = confirmedAt;
        this.confirmedAt = confirmedAt;
        this.confirmedBy = confirmedBy;
        this.method = method;
        this.areaId = property.areaId();
        this.buildingId = property.buildingId();
        this.roomId = property.roomId();
        this.depositId = links.depositId();
        this.rentalContractId = links.rentalContractId();
        this.settlementId = links.settlementId();
        this.transferId = links.transferId();
        this.adjustsId = links.adjustsId();
        this.adjustedPaymentId = links.adjustedPaymentId();
        this.correctionKind = links.correctionKind();
        this.note = note;
    }

    public CashEntry(Payment payment, UUID areaId, UUID buildingId, UUID roomId, String note, Instant recordedAt) {
        super(payment.getHostId(), payment.getSource(), payment.getAmount());
        this.payment = payment;
        this.method = payment.getMethod();
        this.confirmedAt = recordedAt;
        this.direction = "IN";
        this.origin = "INVOICE_PAYMENT";
        this.affectsProfit = true;
        this.occurredAt = payment.getPaidAt();
        this.recordedAt = recordedAt;
        this.note = note;
        this.categoryCode = "BUSINESS_REVENUE";
        this.areaId = areaId;
        this.buildingId = buildingId;
        this.roomId = roomId;
    }
}
