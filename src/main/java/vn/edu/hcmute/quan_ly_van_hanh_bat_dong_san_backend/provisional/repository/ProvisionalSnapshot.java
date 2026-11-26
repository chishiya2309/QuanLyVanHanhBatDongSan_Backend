package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Immutable projections of one PostgreSQL statement snapshot. Unknown columns remain part of its hash. */
public record ProvisionalSnapshot(Period period, List<Service> services, List<Revision> revisions,
        List<Requirement> requirements, List<Reading> readings, List<Usage> usages, List<Adjustment> adjustments,
        List<Segment> segments, RentWaiver rentWaiver) {
    public ProvisionalSnapshot(Period period, List<Service> services, List<Revision> revisions,
            List<Requirement> requirements, List<Reading> readings, List<Usage> usages, List<Adjustment> adjustments) {
        this(period, services, revisions, requirements, readings, usages, adjustments, List.of(), null);
    }
    public ProvisionalSnapshot {
        services=List.copyOf(services); revisions=List.copyOf(revisions); requirements=List.copyOf(requirements);
        segments=List.copyOf(segments);
        readings=List.copyOf(readings); usages=List.copyOf(usages); adjustments=List.copyOf(adjustments);
    }
    @JsonIgnoreProperties(ignoreUnknown=true) @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Period(UUID id, UUID tenancyId, LocalDate fromDate, LocalDate toDate, LocalDate cycleStart,
            LocalDate cycleEnd, String status, long version, UUID contractId, UUID hostId, UUID customerId,
            UUID roomHostId, UUID customerHostId, UUID roomId, String roomCode, UUID buildingId, String buildingName,
            String rentalStatus, LocalDate contractStart, LocalDate tenancyFrom, LocalDate tenancyTo, String invoiceStatus) {}
    @JsonIgnoreProperties(ignoreUnknown=true) @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Service(UUID id, UUID roomId, UUID serviceId, UUID hostId, String name, String unit,
            ChargeMethod method, Instant appliedAt, UUID buildingServiceConfigId) {}
    @JsonIgnoreProperties(ignoreUnknown=true) @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Revision(UUID id, UUID serviceId, UUID roomServiceConfigId, UUID buildingServiceConfigId,
            Instant effectiveFrom, Instant effectiveTo, BigDecimal unitPrice, Boolean prorate, boolean enabled) {}
    @JsonIgnoreProperties(ignoreUnknown=true) @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Requirement(UUID id, UUID periodId, UUID roomServiceId, UUID roomRevisionId, Instant basisAt,
            String method, String serviceName, String unit) {}
    @JsonIgnoreProperties(ignoreUnknown=true) @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Reading(UUID id, UUID periodId, UUID roomServiceId, UUID requirementId,
            BigDecimal startIndex, BigDecimal endIndex) {}
    @JsonIgnoreProperties(ignoreUnknown=true) @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Usage(UUID id, UUID periodId, UUID roomServiceId, BigDecimal quantity, Long manualAmount) {}
    @JsonIgnoreProperties(ignoreUnknown=true) @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Adjustment(UUID id, UUID periodId, String type, String description, Long amount, Boolean rentDiscount) {
        public Adjustment(UUID id, UUID periodId, String type, String description, Long amount) {
            this(id, periodId, type, description, amount, false);
        }
    }
    @JsonIgnoreProperties(ignoreUnknown=true) @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Segment(UUID readingId, Instant fromAt, Instant toAt, BigDecimal startIndex, BigDecimal endIndex,
                          String event, String reason, UUID confirmedBy, Instant confirmedAt) {}
    @JsonIgnoreProperties(ignoreUnknown=true) @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record RentWaiver(long id, UUID periodId, boolean active, String reason, UUID recordedBy, Instant recordedAt) {}
}
