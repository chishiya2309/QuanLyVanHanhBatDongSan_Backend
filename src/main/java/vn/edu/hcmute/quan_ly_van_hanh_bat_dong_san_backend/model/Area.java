package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "areas", indexes = {
    @Index(name = "idx_area_host_id", columnList = "host_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Area {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "host_id", nullable = false)
    private Host host;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    // Quan hệ 1 - 1..* với PropertyActivityRecord (lịch sử bật/tắt trạng thái)
    @OneToMany(mappedBy = "area", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<PropertyActivityRecord> activityRecords = new ArrayList<>();

    // Quan hệ 0..1 - 0..* với Building
    @OneToMany(mappedBy = "area", fetch = FetchType.LAZY)
    @Builder.Default
    private List<Building> buildings = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    // --- Domain Methods theo đúng UML Diagram v3 ---

    public void update(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    /**
     * Đồng bộ thêm lịch sử trạng thái
     */
    public void addActivityRecord(PropertyActivityRecord record) {
        if (this.activityRecords == null) {
            this.activityRecords = new ArrayList<>();
        }
        this.activityRecords.add(record);
        record.setArea(this);
    }

    /**
     * Đồng bộ thêm tòa nhà trực thuộc
     */
    public void addBuilding(Building building) {
        if (this.buildings == null) {
            this.buildings = new ArrayList<>();
        }
        this.buildings.add(building);
        building.setArea(this);
    }
}