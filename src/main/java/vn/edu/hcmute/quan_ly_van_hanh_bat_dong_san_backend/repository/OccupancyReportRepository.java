package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OccupancyReportRepository extends Repository<Room, UUID> {

    interface RoomRow {
        UUID getRoomId();
        String getCode();
        String getName();
        UUID getBuildingId();
        String getBuildingName();
        UUID getAreaId();
        String getAreaName();
        BigDecimal getArea();
        BigDecimal getDefaultRent();
        Instant getCreatedAt();
        boolean getMaintenance();
        boolean getAreaActive();
        boolean getBuildingActive();
    }

    interface StateRow {
        UUID getRoomId();
        RoomStatus getFromStatus();
        RoomStatus getToStatus();
        Instant getChangedAt();
    }

    interface HandoverRow {
        UUID getRoomId();
        UUID getTenancyId();
        HandoverType getType();
    }

    interface TenancyRow {
        UUID getRoomId();
        UUID getTenancyId();
    }

    @Query("""
            select r.id as roomId, r.code as code, r.name as name, b.id as buildingId,
                   b.name as buildingName, a.id as areaId, a.name as areaName, r.area as area,
                   r.defaultRent as defaultRent, r.maintenance as maintenance, r.createdAt as createdAt,
                   a.active as areaActive, b.active as buildingActive
            from Room r join r.floor f join f.building b join b.area a
            where a.host.id = :hostId
              and a.id = coalesce(:areaId, a.id)
              and b.id = coalesce(:buildingId, b.id)
            """)
    List<RoomRow> rooms(@Param("hostId") UUID hostId, @Param("areaId") UUID areaId,
                       @Param("buildingId") UUID buildingId);

    // A transfer closes the old tenancy on the same calendar day that the new one starts.
    @Query("""
            select t.room.id as roomId, t.id as tenancyId from RoomTenancy t
            join t.rentalContract c
            where t.room.id in :roomIds and c.host.id = :hostId and c.status = 'ACTIVE'
              and :day between c.startDate and c.endDate
              and t.fromDate <= :day and (t.toDate is null or t.toDate >= :day)
              and not exists (select 1 from RoomTenancy successor
                  where successor.rentalContract = c and successor.fromDate <= :day
                    and (successor.fromDate > t.fromDate
                         or (successor.fromDate = t.fromDate and successor.createdAt > t.createdAt)))
            """)
    List<TenancyRow> effectiveTenancies(@Param("roomIds") Collection<UUID> roomIds, @Param("day") LocalDate day,
                                         @Param("hostId") UUID hostId);

    @Query("""
            select distinct d.room.id from DepositContract d
            where d.room.id in :roomIds and d.host.id = :hostId and d.status = 'RESERVED'
            """)
    List<UUID> reservedRooms(@Param("roomIds") Collection<UUID> roomIds, @Param("hostId") UUID hostId);

    @Query("""
            select s.room.id as roomId, s.fromStatus as fromStatus, s.toStatus as toStatus,
                   s.changedAt as changedAt
            from RoomStateRecord s
            where s.room.id in :roomIds and s.changedAt <= :now and s.changedAt = (
                select max(prior.changedAt) from RoomStateRecord prior
                where prior.room.id = s.room.id and prior.changedAt <= :now
            )
            """)
    List<StateRow> latestStates(@Param("roomIds") Collection<UUID> roomIds, @Param("now") Instant now);

    @Query("""
            select distinct s.room.id from RoomStateRecord s
            where s.room.id in :roomIds and s.changedAt > :now
            """)
    List<UUID> futureStateRooms(@Param("roomIds") Collection<UUID> roomIds, @Param("now") Instant now);

    @Query("""
            select distinct h.roomTenancy.room.id as roomId, h.roomTenancy.id as tenancyId, h.type as type
            from HandoverReport h
            where h.roomTenancy.room.id in :roomIds and h.confirmed = true
              and h.roomTenancy.rentalContract.host.id = :hostId
              and h.recordedAt <= :now and h.occurredAt <= :now
            """)
    List<HandoverRow> confirmedHandovers(@Param("roomIds") Collection<UUID> roomIds, @Param("now") Instant now,
                                         @Param("hostId") UUID hostId);

    interface BuildingRow {
        UUID getBuildingId();
        String getBuildingName();
        UUID getAreaId();
        String getAreaName();
    }

    interface LeasePeriod {
        UUID getRoomId();
        UUID getTenancyId();
        UUID getContractId();
        RentalStatus getStatus();
        LocalDate getStartDate();
        LocalDate getEndDate();
        LocalDate getFromDate();
        LocalDate getToDate();
        LocalDate getEndedAt();
        LocalDate getTransferDate();
        Instant getContractCreatedAt();
    }

    interface ExtensionRow {
        UUID getContractId();
        LocalDate getOldEndDate();
        LocalDate getNewEndDate();
        Instant getRecordedAt();
    }

    interface ActivityRow {
        UUID getPropertyId();
        Instant getChangedAt();
        boolean getActive();
    }

    @Query("""
            select b.id as buildingId, b.name as buildingName, a.id as areaId, a.name as areaName
            from Building b join b.area a
            where a.host.id = :hostId and a.id = coalesce(:areaId, a.id)
              and b.id = coalesce(:buildingId, b.id)
            """)
    List<BuildingRow> buildings(UUID hostId, UUID areaId, UUID buildingId);

    // The old assignment ends exclusively on transfer day, while lease and termination end dates are inclusive.
    @Query("""
            select r.id as roomId, t.id as tenancyId, c.id as contractId, c.status as status,
                   c.startDate as startDate, c.endDate as endDate, t.fromDate as fromDate,
                   case when exists (select 1 from RoomTenancy successor
                       where successor.rentalContract = c and successor.fromDate = t.toDate
                         and (successor.fromDate > t.fromDate or successor.createdAt > t.createdAt))
                       then t.toDate else null end as transferDate,
                   t.toDate as toDate, termination.endedAt as endedAt, c.createdAt as contractCreatedAt
            from RoomTenancy t join t.room r join t.rentalContract c
            left join TerminationRecord termination on termination.rentalContract = c
              and termination.status = 'CONFIRMED' and termination.recordedAt <= :now
            where r.id in :roomIds and c.host.id = :hostId and c.status <> 'DRAFT'
              and t.fromDate <= :asOfDate and c.startDate <= :asOfDate
            """)
    List<LeasePeriod> leasePeriods(UUID hostId, Collection<UUID> roomIds, LocalDate asOfDate, Instant now);

    @Query("""
            select m.rentalContract.id as contractId, m.oldEndDate as oldEndDate,
                   m.newEndDate as newEndDate, m.recordedAt as recordedAt
            from Amendment m
            where m.rentalContract.host.id = :hostId and m.rentalContract.id in :contractIds
            order by m.recordedAt, m.id
            """)
    List<ExtensionRow> extensions(UUID hostId, Collection<UUID> contractIds);

    @Query("""
            select coalesce(a.id, b.id) as propertyId, p.changedAt as changedAt, p.active as active
            from PropertyActivityRecord p left join p.area a left join p.building b
            left join b.area ba left join a.host ah left join ba.host bh
            where coalesce(ah.id, bh.id) = :hostId
              and coalesce(a.id, ba.id) = coalesce(:areaId, a.id, ba.id)
              and (b.id is null or b.id = coalesce(:buildingId, b.id))
              and p.changedAt <= :now
            order by p.changedAt
            """)
    List<ActivityRow> activity(UUID hostId, UUID areaId, UUID buildingId, Instant now);

    @Query("""
            select s.room.id as roomId, s.fromStatus as fromStatus, s.toStatus as toStatus,
                   s.changedAt as changedAt
            from RoomStateRecord s where s.room.id in :roomIds and s.changedAt <= :now
            order by s.changedAt
            """)
    List<StateRow> stateHistory(Collection<UUID> roomIds, Instant now);
}
