package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import jakarta.persistence.*;
import lombok.Getter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** JPA schema mappings for UC38; UsageRepository also uses JDBC for exact locking and bulk operations. */
public final class UsageEntities {

    @Entity(name = "UC38ServiceUsage")
    @Table(name = "service_usages")
    @Getter
    public static class ServiceUsage {
        @Id
        @Column(nullable = false)
        private UUID id;

        @Column(name = "period_id", nullable = false)
        private UUID periodId;

        @Column(name = "room_service_id", nullable = false)
        private UUID roomServiceId;

        @Column(name = "quantity", columnDefinition = "numeric")
        private BigDecimal quantity;

        @Column(name = "manual_amount")
        private Long manualAmount;

        @Column(name = "recorded_by", nullable = false)
        private UUID recordedBy;

        @Column(name = "recorded_at", nullable = false)
        private Instant recordedAt;

        @Column(name = "version", nullable = false)
        private long version;

        protected ServiceUsage() {}

        public ServiceUsage(UUID id, UUID periodId, UUID roomServiceId, BigDecimal quantity, Long manualAmount, UUID recordedBy, Instant recordedAt, long version) {
            this.id = id;
            this.periodId = periodId;
            this.roomServiceId = roomServiceId;
            this.quantity = quantity;
            this.manualAmount = manualAmount;
            this.recordedBy = recordedBy;
            this.recordedAt = recordedAt;
            this.version = version;
        }
    }

    @Entity(name = "UC38PeriodAdjustment")
    @Table(name = "period_adjustments")
    @Getter
    public static class PeriodAdjustment {
        @Id
        @Column(nullable = false)
        private UUID id;

        @Column(name = "period_id", nullable = false)
        private UUID periodId;

        @Column(name = "type", nullable = false, length = 50)
        private String type;

        @Column(name = "description", nullable = false, length = 500)
        private String description;

        @Column(name = "amount", nullable = false)
        private Long amount;

        @Column(name = "recorded_by", nullable = false)
        private UUID recordedBy;

        @Column(name = "recorded_at", nullable = false)
        private Instant recordedAt;

        @Column(name = "version", nullable = false)
        private long version;

        protected PeriodAdjustment() {}

        public PeriodAdjustment(UUID id, UUID periodId, String type, String description, Long amount, UUID recordedBy, Instant recordedAt, long version) {
            this.id = id;
            this.periodId = periodId;
            this.type = type;
            this.description = description;
            this.amount = amount;
            this.recordedBy = recordedBy;
            this.recordedAt = recordedAt;
            this.version = version;
        }
    }

    private UsageEntities() {}
}
