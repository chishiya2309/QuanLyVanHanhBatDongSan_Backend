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
    protected CashEntry() {}

    public CashEntry(Payment payment, UUID areaId, UUID buildingId, UUID roomId, String note, Instant recordedAt) {
        super(payment.getHostId(), payment.getSource(), payment.getAmount());
        this.payment = payment;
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
