package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "termination_records", indexes = {
        @Index(name = "idx_termination_records_rental_contract_id", columnList = "rental_contract_id"),
        @Index(name = "idx_termination_records_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TerminationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rental_contract_id", nullable = false, unique = true)
    private RentalContract rentalContract;

    @Column(name = "ended_at", nullable = false)
    private LocalDate endedAt;

    @Column(name = "deposit_held", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal depositHeld = BigDecimal.ZERO;

    @Column(name = "debt_remaining", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal debtRemaining = BigDecimal.ZERO;

    @Column(name = "deduction_amount", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal deductionAmount = BigDecimal.ZERO;

    @Column(name = "refund_due", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal refundDue = BigDecimal.ZERO;

    @Column(name = "reason", nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "deduction_reason", columnDefinition = "TEXT")
    private String deductionReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private SettlementStatus status = SettlementStatus.CONFIRMED;

    @Column(name = "recorded_at", nullable = false)
    @Builder.Default
    private Instant recordedAt = Instant.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private Account createdBy;
}
