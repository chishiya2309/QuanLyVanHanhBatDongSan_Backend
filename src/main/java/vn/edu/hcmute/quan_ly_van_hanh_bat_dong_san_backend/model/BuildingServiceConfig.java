package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "building_service_configs", uniqueConstraints = @UniqueConstraint(name = "uk_building_service_config", columnNames = {"building_id", "service_id"}))
@Getter @NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BuildingServiceConfig {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "building_id", nullable = false, updatable = false) private Building building;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false, updatable = false) private CatalogService catalogService;
    @Column(name = "default_for_new_room", nullable = false) private boolean defaultForNewRoom;
    @Column(name = "initialized_at", nullable = false, updatable = false) private Instant initializedAt;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public BuildingServiceConfig(Building building, CatalogService service, boolean defaultForNewRoom, Instant at) {
        this.building = Objects.requireNonNull(building);
        this.catalogService = Objects.requireNonNull(service);
        this.defaultForNewRoom = defaultForNewRoom;
        this.initializedAt = this.createdAt = this.updatedAt = Objects.requireNonNull(at);
    }
    public void setDefaultForNewRoom(boolean enabled, Instant at) {
        if (at.isBefore(updatedAt)) throw new IllegalArgumentException("Clock moved backwards");
        defaultForNewRoom = enabled;
        updatedAt = at;
    }
}
