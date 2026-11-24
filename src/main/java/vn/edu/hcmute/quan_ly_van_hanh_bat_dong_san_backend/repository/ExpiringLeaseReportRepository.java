package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ExpiringLeaseReportRepository extends Repository<RentalContract, UUID> {
    interface LeaseRow {
        UUID getContractId();
        String getContractNumber();
        UUID getRoomId();
        String getRoomCode();
        String getBuildingName();
        String getCustomerName();
        String getCustomerPhone();
        LocalDate getEndDate();
        BigDecimal getDepositRequired();
        boolean getInvalidDates();
        boolean getOverlapping();
        boolean getVacant();
        boolean getConfirmedMoveOut();
    }

    @Query("""
            select c.id as contractId, c.contractNumber as contractNumber, r.id as roomId,
                   r.code as roomCode, b.name as buildingName, case when :includePrivate = true then customer.fullName else null end as customerName,
                   case when :includePrivate = true then customer.phone else null end as customerPhone,
                   c.endDate as endDate,
                   case when :includePrivate = true then c.depositRequired else null end as depositRequired,
                   case when c.endDate < c.startDate or t.toDate < t.fromDate
                        or (c.endDate >= :day and t.toDate < :day)
                        or exists (select 1 from Amendment m where m.rentalContract = c
                            and (m.newEndDate <= m.oldEndDate or m.newEndDate > c.endDate
                                or (m.newEndDate <> c.endDate and not exists (
                                    select 1 from Amendment later where later.rentalContract = c
                                    and later.recordedAt > m.recordedAt))))
                        then true else false end as invalidDates,
                   case when exists (select 1 from RoomTenancy other join other.rentalContract oc
                        where other.room = r and oc.host.id = :hostId and oc.status = 'ACTIVE'
                          and oc.id <> c.id and oc.endDate >= oc.startDate
                          and greatest(t.fromDate, c.startDate, other.fromDate, oc.startDate)
                              <= least(coalesce(t.toDate, c.endDate), c.endDate,
                                       coalesce(other.toDate, oc.endDate), oc.endDate)
                   ) then true else false end as overlapping,
                   case when exists (select 1 from RoomStateRecord s where s.room = r
                        and s.toStatus = 'VACANT' and s.changedAt <= :now
                        and not exists (select 1 from RoomStateRecord newer where newer.room = r
                            and newer.changedAt > s.changedAt and newer.changedAt <= :now))
                        then true else false end as vacant,
                   case when exists (select 1 from HandoverReport h where h.roomTenancy = t
                        and h.type = 'MOVE_OUT' and h.confirmed = true
                        and h.recordedAt <= :now and h.occurredAt <= :now)
                        then true else false end as confirmedMoveOut
            from RoomTenancy t join t.rentalContract c join t.room r join r.floor f join f.building b join b.area a
            left join c.customer customer on customer.host.id = :hostId and :includePrivate = true
            where c.host.id = :hostId and a.host.id = :hostId and c.status = 'ACTIVE'
              and a.id = coalesce(:areaId, a.id) and b.id = coalesce(:buildingId, b.id)
              and c.startDate <= :day and t.fromDate <= :day
              and (c.endDate between :fromDate and :toDate
                   or (:includeEarlierOverdue = true and c.endDate < :day)
                   or c.endDate < c.startDate or c.endDate is null)
              and not exists (select 1 from RoomTenancy successor
                  where successor.rentalContract = c and successor.fromDate <= :day
                    and (successor.fromDate > t.fromDate
                         or (successor.fromDate = t.fromDate and successor.createdAt > t.createdAt)))
            """)
    List<LeaseRow> leases(@Param("hostId") UUID hostId, @Param("areaId") UUID areaId,
                          @Param("buildingId") UUID buildingId, @Param("day") LocalDate day,
                          @Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate,
                          @Param("includeEarlierOverdue") boolean includeEarlierOverdue,
                          @Param("now") Instant now, @Param("includePrivate") boolean includePrivate);
}
