package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerLookupDtos.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerLookupQuery;
import java.time.LocalDate;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerLookupMessages.INACCESSIBLE;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerLookupQuery.Mode.CURRENT;

@Repository
@RequiredArgsConstructor
public class CustomerLookupRepository {
    private final EntityManager entities;
    private static final String CUSTOMER_FIELDS = "c.id as id,c.fullName as fullName,c.phone as phone,"
            + "c.identityType as identityType,c.identityNo as identityNo";
    private static final String TENANCIES = " from RoomTenancy t join t.rentalContract rc ";
    private static final String ACTUAL = "rc.status<>:draftStatus and t.fromDate<=:today";
    private static final String CURRENT_ACTUAL = "rc.status=:activeStatus and t.fromDate<=:today"
            + " and (t.toDate is null or t.toDate>:today)";
    private static final String ROOMS = """
             left join rooms r on r.id=t.room_id
             left join floors f on f.id=r.floor_id
             left join buildings b on b.id=f.building_id
             left join areas a on a.id=b.area_id
            """;
    private static final String STAYS = """
             from room_tenancies t join rental_contracts rc on rc.id=t.rental_contract_id
             join contracts k on k.id=rc.id
            """;
    private static final String STARTED = "rc.status<>'DRAFT' and t.from_date<=:today";
    private static final String CURRENT_STAY = "rc.status='ACTIVE' and t.from_date<=:today and (t.to_date is null or t.to_date>:today)";
    public List<Tuple> currentRentalProfileRooms(UUID accountId, UUID customerId, UUID hostId, LocalDate today) {
        String sql = """
                select cast(r.id as varchar) as room_id, r.code as room_code, r.name as room_name, r.area as room_area,
                    f.name as floor_name, b.name as building_name, b.address as building_address,
                    k.contract_number as contract_number, t.rent as rent, rc.deposit_required as deposit_required,
                    rc.start_date as start_date, rc.end_date as end_date,
                    case
                        when c.host_id<>:hostId or k.host_id<>:hostId or a.host_id<>:hostId then 'FORBIDDEN'
                        when t.id is null or t.from_date is null or t.to_date<t.from_date
                            or r.id is null or f.id is null or b.id is null or a.host_id is null then 'INVALID_LINK'
                        else 'VALID'
                    end as link_status
                from customers c
                join contracts k on k.customer_id=c.id
                join rental_contracts rc on rc.id=k.id
                left join room_tenancies t on t.rental_contract_id=rc.id
                """ + ROOMS + """
                where c.id=:customerId and c.account_id=:accountId and k.contract_type='RENTAL'
                  and rc.status='ACTIVE'
                  and ((t.id is null and (rc.start_date is null or rc.start_date<=:today))
                       or (t.id is not null and (t.from_date is null or
                           (t.from_date<=:today and (t.to_date is null or t.to_date>:today or t.to_date<t.from_date)))))
                order by r.code, r.id
                """;
        return entities.createNativeQuery(sql, Tuple.class)
                .setParameter("accountId", accountId).setParameter("customerId", customerId)
                .setParameter("hostId", hostId).setParameter("today", today).getResultList();
    }

    public List<Tuple> currentRoomAssets(Collection<UUID> roomIds, UUID hostId) {
        if (roomIds == null || roomIds.isEmpty()) return List.of();
        String sql = """
                select cast(ap.room_id as varchar) as room_id, ast.name as asset_name, ast.condition as asset_condition
                from asset_placements ap
                join assets ast on ast.id = ap.asset_id
                where ap.room_id in (:roomIds) and ap.to_at is null and ast.host_id = :hostId
                order by ast.name
                """;
        return entities.createNativeQuery(sql, Tuple.class)
                .setParameter("roomIds", roomIds)
                .setParameter("hostId", hostId)
                .getResultList();
    }

    public void requireRoom(UUID hostId, UUID roomId) {
        if (roomId == null) return;
        long count = query("""
                select count(r) from Room r join r.floor f join f.building b join b.area a
                where r.id=:roomId and a.host.id=:hostId
                """, Long.class, Map.of("hostId", hostId, "roomId", roomId)).getSingleResult();
        if (count == 0) throw new CustomerFailure(HttpStatus.NOT_FOUND, INACCESSIBLE);
    }

    public void requireCustomer(UUID hostId, UUID customerId) {
        long count = query("select count(c) from Customer c where c.id=:customerId and c.host.id=:hostId",
                Long.class, Map.of("hostId", hostId, "customerId", customerId)).getSingleResult();
        if (count == 0) throw new CustomerFailure(HttpStatus.NOT_FOUND,
                vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerMessages.NOT_FOUND);
    }

    public void validateCandidates(UUID hostId, CustomerLookupQuery query, LocalDate today) {
        var parameters = parameters(hostId, today);
        String predicate = nativeCandidates(query, parameters);
        validate(predicate, parameters);
    }

    public void validateCustomer(UUID hostId, UUID customerId, LocalDate today) {
        var parameters = parameters(hostId, today);
        parameters.put("customerId", customerId);
        validate("c.host_id=:hostId and c.id=:customerId", parameters);
    }

    // Native scalar checks also see broken JOINED inheritance rows hidden by polymorphic JPQL.
    private void validate(String predicate, Map<String, Object> parameters) {
        String source = """
                 from customers c join contracts k on k.customer_id=c.id
                 left join rental_contracts rc on rc.id=k.id
                 left join room_tenancies t on t.rental_contract_id=rc.id
                """ + ROOMS + " where " + predicate + " and (k.contract_type='RENTAL' or rc.id is not null)";
        if (exists(source + " and " + STARTED + " and (k.host_id<>:hostId or a.host_id<>:hostId)", parameters))
            throw new CustomerFailure(HttpStatus.NOT_FOUND, INACCESSIBLE);
        String invalid = """
                k.contract_type<>'RENTAL' or rc.status not in ('ACTIVE','TERMINATED') or t.from_date is null
                or r.id is null or f.id is null or b.id is null or a.id is null
                or r.code is null or r.name is null or b.name is null
                or k.contract_number is null or rc.start_date is null or rc.end_date is null
                or rc.end_date<=rc.start_date
                or (t.to_date is null and rc.status<>'ACTIVE')
                or (rc.status='ACTIVE' and exists (select 1 from termination_records tr
                    where tr.rental_contract_id=rc.id and tr.status in ('CONFIRMED','SETTLED') and tr.ended_at<=:today))
                or (t.to_date is not null and t.to_date<t.from_date)
                """;
        if (exists(source + " and (rc.id is null or (rc.status<>'DRAFT' and t.id is not null"
                + " and (t.from_date is null or t.from_date<=:today) and (" + invalid + ")))", parameters))
            throw new CustomerLookupFailure();
    }

    private boolean exists(String fromAndWhere, Map<String, Object> parameters) {
        return !bind(entities.createNativeQuery("select c.id " + fromAndWhere), parameters)
                .setMaxResults(1).getResultList().isEmpty();
    }

    public long count(UUID hostId, CustomerLookupQuery query, LocalDate today) {
        var parameters = parameters(hostId, today);
        return query("select count(c) from Customer c where " + eligible(query, parameters), Long.class, parameters).getSingleResult();
    }

    public List<CustomerItem> page(UUID hostId, CustomerLookupQuery query, LocalDate today, int page) {
        var parameters = parameters(hostId, today);
        long offset = (long) page * query.size();
        var customers = offset > Integer.MAX_VALUE ? largeOffsetPage(query, parameters, offset)
                : query("select " + CUSTOMER_FIELDS + " from Customer c where " + eligible(query, parameters)
                        + " order by c.fullName asc,c.id asc", Tuple.class, parameters)
                        .setFirstResult((int) offset).setMaxResults(query.size()).getResultList();
        if (customers.isEmpty()) return List.of();
        var customerIds = customers.stream().map(c -> c.get("id", UUID.class)).toList();
        var stays = stays(hostId, customerIds, today, query.mode() == CURRENT);
        return customers.stream().map(c -> customer(c, stays.getOrDefault(c.get("id", UUID.class), List.of()))).toList();
    }

    private List<Tuple> largeOffsetPage(CustomerLookupQuery query, Map<String, Object> parameters, long offset) {
        // JPA setFirstResult takes int; retain the existing long-offset contract through a native JPA projection.
        parameters.put("size", query.size());
        parameters.put("offset", offset);
        String sql = """
                select c.id as id,c.full_name as "fullName",c.phone as phone,
                c.identity_type as "identityType",c.identity_no as "identityNo" from customers c where
                """ + nativeEligible(query, parameters) + " order by c.full_name asc,c.id asc limit :size offset :offset";
        List<?> rows = bind(entities.createNativeQuery(sql, Tuple.class), parameters).getResultList();
        return rows.stream().map(Tuple.class::cast).toList();
    }

    public List<Stay> history(UUID hostId, UUID customerId, LocalDate today) {
        return stays(hostId, List.of(customerId), today, false).getOrDefault(customerId, List.of());
    }

    private Map<UUID, List<Stay>> stays(UUID hostId, List<UUID> customerIds, LocalDate today, boolean currentOnly) {
        var parameters = parameters(hostId, today);
        parameters.put("customerIds", customerIds);
        String jpql = """
                select rc.customer.id as customerId,t.id as tenancyId,r.id as roomId,r.code as roomCode,
                r.name as roomName,b.id as buildingId,b.name as buildingName,rc.id as contractId,
                rc.contractNumber as contractNumber,rc.startDate as contractStartDate,rc.endDate as contractEndDate,
                t.fromDate as fromDate,t.toDate as toDate,rc.status as contractStatus
                """ + TENANCIES + " join t.room r join r.floor f join f.building b join b.area a"
                + " where rc.customer.id in (:customerIds) and rc.host.id=:hostId and a.host.id=:hostId and "
                + (currentOnly ? CURRENT_ACTUAL : ACTUAL) + " order by t.fromDate desc,t.id asc";
        Map<UUID, List<Stay>> grouped = new HashMap<>();
        for (var row : query(jpql, Tuple.class, parameters).getResultList())
            grouped.computeIfAbsent(row.get("customerId", UUID.class), ignored -> new ArrayList<>()).add(stay(row, today));
        grouped.replaceAll((id, items) -> List.copyOf(items));
        return grouped;
    }

    private Stay stay(Tuple row, LocalDate today) {
        LocalDate from = row.get("fromDate", LocalDate.class);
        LocalDate to = row.get("toDate", LocalDate.class);
        RentalStatus status = row.get("contractStatus", RentalStatus.class);
        return new Stay(row.get("tenancyId", UUID.class), row.get("roomId", UUID.class), row.get("roomCode", String.class),
                row.get("roomName", String.class), row.get("buildingId", UUID.class), row.get("buildingName", String.class),
                row.get("contractId", UUID.class), row.get("contractNumber", String.class),
                row.get("contractStartDate", LocalDate.class), row.get("contractEndDate", LocalDate.class), from, to, status,
                status == RentalStatus.ACTIVE && !from.isAfter(today) && (to == null || today.isBefore(to)));
    }

    private String nativeCandidates(CustomerLookupQuery query, Map<String, Object> parameters) {
        String predicate = "c.host_id=:hostId";
        if (query.q() != null) {
            parameters.put("pattern", pattern(query.q()));
            predicate += " and (lower(c.full_name) like :pattern escape '!' or lower(c.phone) like :pattern escape '!'"
                    + " or lower(c.identity_no) like :pattern escape '!')";
        }
        if (query.roomId() != null) {
            parameters.put("roomId", query.roomId());
            predicate += " and exists (select 1" + STAYS + " where k.customer_id=c.id and " + STARTED + " and t.room_id=:roomId)";
        }
        return predicate;
    }

    private String nativeEligible(CustomerLookupQuery query, Map<String, Object> parameters) {
        String predicate = nativeCandidates(query, parameters);
        if (query.mode() == CURRENT) predicate += " and exists (select 1" + STAYS
                + " where k.customer_id=c.id and " + CURRENT_STAY + (query.roomId() == null ? "" : " and t.room_id=:roomId") + ")";
        return predicate;
    }

    private String eligible(CustomerLookupQuery query, Map<String, Object> parameters) {
        String predicate = "c.host.id=:hostId";
        if (query.q() != null) {
            parameters.put("pattern", pattern(query.q()));
            predicate += " and (lower(c.fullName) like :pattern escape '!' or lower(c.phone) like :pattern escape '!'"
                    + " or lower(c.identityNo) like :pattern escape '!')";
        }
        if (query.mode() == CURRENT || query.roomId() != null) {
            String room = "";
            if (query.roomId() != null) {
                parameters.put("roomId", query.roomId());
                room = " and t.room.id=:roomId";
            }
            predicate += " and exists (select 1" + TENANCIES + " where rc.customer.id=c.id and "
                    + (query.mode() == CURRENT ? CURRENT_ACTUAL : ACTUAL) + room + ")";
        }
        return predicate;
    }

    private CustomerItem customer(Tuple row, List<Stay> stays) {
        Object identity = row.get("identityType");
        IdentityType type = identity == null ? null : identity instanceof IdentityType value
                ? value : IdentityType.valueOf(identity.toString());
        return new CustomerItem(row.get("id", UUID.class), row.get("fullName", String.class), row.get("phone", String.class),
                type, row.get("identityNo", String.class), stays);
    }

    private String pattern(String q) {
        return "%" + q.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%")
                .replace("_", "!_") + "%";
    }

    private Map<String, Object> parameters(UUID hostId, LocalDate today) {
        return new HashMap<>(Map.of("hostId", hostId, "today", today,
                "draftStatus", RentalStatus.DRAFT, "activeStatus", RentalStatus.ACTIVE));
    }

    private <T> TypedQuery<T> query(String jpql, Class<T> type, Map<String, Object> parameters) {
        return bind(entities.createQuery(jpql, type), parameters);
    }

    private <Q extends Query> Q bind(Q query, Map<String, Object> parameters) {
        for (var parameter : query.getParameters()) query.setParameter(parameter.getName(), parameters.get(parameter.getName()));
        return query;
    }
}
