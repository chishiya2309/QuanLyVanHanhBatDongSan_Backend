package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "handover_meter_snapshots", uniqueConstraints = {
        @UniqueConstraint(name = "uk_handover_report_service", columnNames = {"handover_report_id", "service_id"})
}, indexes = {
        @Index(name = "idx_handover_meter_snapshots_report_id", columnList = "handover_report_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HandoverMeterSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "handover_report_id", nullable = false)
    private HandoverReport handoverReport;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private CatalogService service;

    @Column(name = "index_value", nullable = false, precision = 12, scale = 2)
    private BigDecimal indexValue;

    @Column(name = "recorded_at", nullable = false)
    @Builder.Default
    private Instant recordedAt = Instant.now();
}
