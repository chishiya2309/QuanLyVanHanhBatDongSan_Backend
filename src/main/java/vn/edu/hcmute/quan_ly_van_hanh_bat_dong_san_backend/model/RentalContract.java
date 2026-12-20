package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ContractParties;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "rental_contracts", indexes = {
        @Index(name = "idx_rental_contracts_status", columnList = "status"),
        @Index(name = "idx_rental_contracts_deposit_id", columnList = "deposit_id")
})
@PrimaryKeyJoinColumn(name = "id")
@DiscriminatorValue("RENTAL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RentalContract extends Contract {

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "deposit_required", nullable = false, precision = 18, scale = 2)
    private BigDecimal depositRequired = BigDecimal.ZERO;

    @Column(name = "cycle_months", nullable = false)
    private Integer cycleMonths = 1;

    @Column(name = "billing_anchor", nullable = false)
    private Integer billingAnchor = 1;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @Column(name = "contact_info", length = 500)
    private String contactInfo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private RentalStatus status = RentalStatus.ACTIVE;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deposit_id", unique = true)
    private DepositContract convertedFrom;

    @OneToMany(mappedBy = "rentalContract", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("fromDate ASC, id ASC")
    private List<RoomTenancy> tenancies = new ArrayList<>();

    @OneToMany(mappedBy = "rentalContract", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("recordedAt DESC")
    private List<Amendment> amendments = new ArrayList<>();

    public void addTenancy(RoomTenancy tenancy) {
        if (tenancies == null) {
            tenancies = new ArrayList<>();
        }
        tenancies.add(tenancy);
        tenancy.setRentalContract(this);
    }

    public RoomTenancy getCurrentTenancy() {
        if (tenancies == null || tenancies.isEmpty()) {
            return null;
        }
        return tenancies.stream()
                .filter(t -> t.getToDate() == null || (this.endDate != null && t.getToDate().isEqual(this.endDate)))
                .findFirst()
                .orElse(tenancies.get(tenancies.size() - 1));
    }

    public Amendment extend(LocalDate until, String reason, Account actor) {
        Amendment amendment = Amendment.builder()
                .rentalContract(this)
                .oldEndDate(this.endDate)
                .newEndDate(until)
                .reason(reason != null ? reason.trim() : null)
                .recordedAt(java.time.Instant.now())
                .createdBy(actor)
                .build();
        if (this.amendments == null) {
            this.amendments = new ArrayList<>();
        }
        this.amendments.add(amendment);
        this.endDate = until;
        return amendment;
    }

    public boolean isDraft() {
        return this.status == RentalStatus.DRAFT;
    }

    public boolean isActive() {
        return this.status == RentalStatus.ACTIVE;
    }

    public boolean isTerminated() {
        return this.status == RentalStatus.TERMINATED;
    }

    public void terminate(LocalDate endedAt) {
        this.status = RentalStatus.TERMINATED;
        RoomTenancy current = getCurrentTenancy();
        if (current != null) {
            current.setToDate(endedAt);
        }
    }

    public void updateDraftDetails(Customer customer, BigDecimal depositRequired,
            LocalDate startDate, LocalDate endDate,
            Integer cycleMonths, Integer billingAnchor,
            ContractParties snapshot) {
        setCustomer(customer);
        this.depositRequired = depositRequired != null ? depositRequired : BigDecimal.ZERO;
        this.startDate = startDate;
        this.endDate = endDate;
        this.cycleMonths = cycleMonths != null ? cycleMonths : 1;
        this.billingAnchor = billingAnchor != null ? billingAnchor : 1;
        if (snapshot != null) {
            setPartySnapshot(snapshot);
        }
    }

    public void updateActiveDetails(BigDecimal depositRequired, Integer cycleMonths, Integer billingAnchor,
            String note, String contactInfo) {
        if (depositRequired != null) {
            this.depositRequired = depositRequired;
        }
        if (cycleMonths != null) {
            this.cycleMonths = cycleMonths;
        }
        if (billingAnchor != null) {
            this.billingAnchor = billingAnchor;
        }
        if (note != null) {
            String trimmed = note.trim();
            this.note = trimmed.isEmpty() ? null : trimmed;
        }
        if (contactInfo != null) {
            String trimmed = contactInfo.trim();
            this.contactInfo = trimmed.isEmpty() ? null : trimmed;
        }
    }
}
