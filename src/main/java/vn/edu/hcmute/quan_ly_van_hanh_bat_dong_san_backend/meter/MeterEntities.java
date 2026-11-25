package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import jakarta.persistence.*;
import lombok.Getter;
import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;

/** JPA schema mappings; MeterRepository uses JDBC projections for exact numeric and consistent bulk reads. */
public final class MeterEntities {
    @Entity(name="UC37BillingPeriod") @Table(name="billing_periods") @Getter
    public static class BillingPeriod {
        @Id @Column(nullable=false) private UUID id;
        @Column(name="tenancy_id", nullable=false) private UUID tenancyId;
        @Column(name="from_date", nullable=false) private LocalDate fromDate;
        @Column(name="to_date", nullable=false) private LocalDate toDate;
        @Column(name="cycle_start", nullable=false) private LocalDate cycleStart;
        @Column(name="cycle_end", nullable=false) private LocalDate cycleEnd;
        @Column(name="status", nullable=false, length=255) private String status;
        @Column(name="version", nullable=false) private long version;
        protected BillingPeriod() {}
    }
    @Entity(name="UC37MeterRequirement") @Table(name="period_meter_requirements") @Getter
    public static class MeterRequirement {
        @Id @Column(nullable=false) private UUID id;
        @Column(name="period_id", nullable=false) private UUID periodId;
        @Column(name="room_service_id", nullable=false) private UUID roomServiceId;
        @Column(name="previous_requirement_id", nullable=true) private UUID previousRequirementId;
        @Column(name="initial_period", nullable=false) private boolean initialPeriod;
        @Column(name="basis_at", nullable=false) private Instant basisAt;
        @Column(name="room_revision_id", nullable=false) private UUID roomRevisionId;
        @Column(name="service_name", nullable=false, length=255) private String serviceName;
        @Column(name="unit", nullable=false, length=255) private String unit;
        @Column(name="method", nullable=false, length=255) private String method;
        @Column(name="version", nullable=false) private long version;
        protected MeterRequirement() {}
    }
    @Entity(name="UC37MeterReading") @Table(name="meter_readings") @Getter
    public static class MeterReading {
        @Id @Column(nullable=false) private UUID id;
        @Column(name="requirement_id", nullable=false) private UUID requirementId;
        @Column(name="period_id", nullable=false) private UUID periodId;
        @Column(name="room_service_id", nullable=false) private UUID roomServiceId;
        @Column(name="start_index", nullable=false, columnDefinition="numeric") private BigDecimal startIndex;
        @Column(name="end_index", nullable=false, columnDefinition="numeric") private BigDecimal endIndex;
        @Column(name="source", nullable=false, length=255) private String source;
        @Column(name="source_reading_id", nullable=true) private UUID sourceReadingId;
        @Column(name="source_snapshot_id", nullable=true) private UUID sourceSnapshotId;
        @Column(name="recorded_by", nullable=false) private UUID recordedBy;
        @Column(name="recorded_at", nullable=false) private Instant recordedAt;
        @Column(name="version", nullable=false) private long version;
        protected MeterReading() {}
    }
    public record MeterSegmentId(UUID readingId, Instant fromAt) implements java.io.Serializable {}

    @Entity(name="UC49MeterReadingSegment") @Table(name="meter_reading_segments") @IdClass(MeterSegmentId.class)
    public static class MeterReadingSegment {
        @Id @Column(name="reading_id", nullable=false) private UUID readingId;
        @Id @Column(name="from_at", nullable=false) private Instant fromAt;
        @Column(name="to_at", nullable=false) private Instant toAt;
        @Column(name="start_index", nullable=false, columnDefinition="numeric") private BigDecimal startIndex;
        @Column(name="end_index", nullable=false, columnDefinition="numeric") private BigDecimal endIndex;
        @Column(nullable=false, length=20) private String event;
        @Column(length=500) private String reason;
        @Column(name="confirmed_by", nullable=false) private UUID confirmedBy;
        @Column(name="confirmed_at", nullable=false) private Instant confirmedAt;
        protected MeterReadingSegment() {}
    }

    @Entity(name="UC37Invoice") @Table(name="invoices") @Getter
    public static class Invoice {
        @Id @Column(nullable=false) private UUID id;
        @Column(name="period_id", nullable=false) private UUID periodId;
        @Column(name="lifecycle", nullable=false, length=255) private String lifecycle;
        @Column(name="issued_at", nullable=true) private Instant issuedAt;
        @Column(name="version", nullable=false) private long version;
        protected Invoice() {}
    }
    @Entity(name="UC37HandoverReport") @Table(name="handover_reports") @Getter
    public static class HandoverReport {
        @Id @Column(nullable=false) private UUID id;
        @Column(name="tenancy_id", nullable=false) private UUID tenancyId;
        @Column(name="type", nullable=false, length=255) private String type;
        @Column(name="confirmed", nullable=false) private boolean confirmed;
        @Column(name="occurred_at", nullable=false) private Instant occurredAt;
        @Column(name="version", nullable=false) private long version;
        protected HandoverReport() {}
    }
    @Entity(name="UC37MeterSnapshot") @Table(name="meter_snapshots") @Getter
    public static class MeterSnapshot {
        @Id @Column(nullable=false) private UUID id;
        @Column(name="report_id", nullable=false) private UUID reportId;
        @Column(name="room_service_id", nullable=false) private UUID roomServiceId;
        @Column(name="index_value", nullable=false, columnDefinition="numeric") private BigDecimal indexValue;
        @Column(name="recorded_at", nullable=false) private Instant recordedAt;
        protected MeterSnapshot() {}
    }
    private MeterEntities() {}
}
