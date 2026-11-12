package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ContractParties;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "deposit_contracts", indexes = {
        @Index(name = "idx_deposit_contracts_room_status", columnList = "room_id, status")
})
@PrimaryKeyJoinColumn(name = "id")
@DiscriminatorValue("DEPOSIT")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DepositContract extends Contract {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @Column(name = "amount_required", nullable = false, precision = 18, scale = 2)
    private BigDecimal amountRequired;

    @Column(name = "reserved_from", nullable = false)
    private LocalDate reservedFrom;

    @Column(name = "move_in_date", nullable = false)
    private LocalDate moveInDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private DepositStatus status = DepositStatus.RESERVED;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", columnDefinition = "text")
    private String cancelReason;

    public boolean canModify() {
        return this.status == DepositStatus.DRAFT || this.status == DepositStatus.RESERVED;
    }

    public boolean canCancel() {
        return this.status == DepositStatus.DRAFT || this.status == DepositStatus.RESERVED;
    }

    public boolean canConvertToRental() {
        return this.status == DepositStatus.RESERVED;
    }

    public void markConverted() {
        this.status = DepositStatus.CONVERTED;
    }

    public void cancel(String reason) {
        this.status = DepositStatus.CANCELLED;
        this.cancelReason = reason != null ? reason.trim() : null;
        this.cancelledAt = Instant.now();
    }

    public void updateDetails(Customer customer, Room room, BigDecimal amountRequired,
                              LocalDate reservedFrom, LocalDate moveInDate, String note,
                              ContractParties snapshot) {
        setCustomer(customer);
        this.room = room;
        this.amountRequired = amountRequired;
        this.reservedFrom = reservedFrom;
        this.moveInDate = moveInDate;
        this.note = note;
        if (snapshot != null) {
            setPartySnapshot(snapshot);
        }
    }
}
