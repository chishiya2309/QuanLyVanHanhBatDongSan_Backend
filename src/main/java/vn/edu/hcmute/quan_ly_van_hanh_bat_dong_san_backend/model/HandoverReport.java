package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity(name = "HandoverReport")
@Table(name = "handover_reports", indexes = {
        @Index(name = "idx_handover_reports_tenancy_recorded", columnList = "tenancy_id, recorded_at DESC")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HandoverReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenancy_id", nullable = false)
    private RoomTenancy roomTenancy;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private HandoverType type;

    @Column(name = "confirmed", nullable = false)
    @Builder.Default
    private boolean confirmed = false;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "room_condition", columnDefinition = "TEXT")
    private String roomCondition;

    @Column(name = "recorded_at", nullable = false)
    @Builder.Default
    private Instant recordedAt = Instant.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private Account createdBy;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "handoverReport", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<HandoverAssetCondition> assetConditions = new ArrayList<>();

    @OneToMany(mappedBy = "handoverReport", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<HandoverMeterSnapshot> meterSnapshots = new ArrayList<>();

    public void addAssetCondition(HandoverAssetCondition condition) {
        if (this.assetConditions == null) {
            this.assetConditions = new ArrayList<>();
        }
        this.assetConditions.add(condition);
        condition.setHandoverReport(this);
    }

    public void addMeterSnapshot(HandoverMeterSnapshot snapshot) {
        if (this.meterSnapshots == null) {
            this.meterSnapshots = new ArrayList<>();
        }
        this.meterSnapshots.add(snapshot);
        snapshot.setHandoverReport(this);
    }

    public void clearSnapshots() {
        if (this.assetConditions != null) {
            this.assetConditions.clear();
        }
        if (this.meterSnapshots != null) {
            this.meterSnapshots.clear();
        }
    }

    public void confirm() {
        this.confirmed = true;
    }
}
