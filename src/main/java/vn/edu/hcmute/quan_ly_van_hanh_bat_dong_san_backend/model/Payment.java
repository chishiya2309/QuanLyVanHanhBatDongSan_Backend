package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;
import java.util.UUID;

@Entity(name="FundingPayment")
@Table(name="payments")
@Getter
public class Payment extends FinancialRecord {
    @Column(name="invoice_id") private UUID invoiceId;
    @Column(nullable=false,length=20) private String method;
    @Column(nullable=false,length=20) private String status;
    @Column(name="paid_at",nullable=false) private Instant paidAt;
    @Column(length=500) private String note;
    @Column(name="cancel_reason",length=500) private String cancelReason;
    protected Payment() {}

    public Payment(UUID hostId, FundingSource source, UUID invoiceId, long amount, Instant paidAt, String note) {
        super(hostId, source, amount);
        this.invoiceId = invoiceId;
        this.method = "CASH";
        this.status = "CONFIRMED";
        this.paidAt = paidAt;
        this.note = note;
    }
}
