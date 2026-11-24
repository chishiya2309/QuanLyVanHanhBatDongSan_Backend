package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;

import java.util.UUID;

@Entity
@Table(name = "handover_asset_conditions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_handover_report_asset", columnNames = {"handover_report_id", "asset_id"})
}, indexes = {
        @Index(name = "idx_handover_asset_conditions_report_id", columnList = "handover_report_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HandoverAssetCondition {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "handover_report_id", nullable = false)
    private HandoverReport handoverReport;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition", nullable = false, length = 30)
    private AssetState condition;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;
}
