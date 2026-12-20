package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RentalContractRepository
        extends JpaRepository<RentalContract, UUID>, JpaSpecificationExecutor<RentalContract> {

    Optional<RentalContract> findByIdAndHost_Id(UUID id, UUID hostId);

    Optional<RentalContract> findByIdAndCustomer_Id(UUID id, UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rc FROM RentalContract rc WHERE rc.id = :id AND rc.host.id = :hostId")
    Optional<RentalContract> findByIdAndHost_IdForUpdate(@Param("id") UUID id, @Param("hostId") UUID hostId);

    boolean existsByConvertedFrom_Id(UUID depositContractId);

    Optional<RentalContract> findByConvertedFrom_Id(UUID depositContractId);

    Optional<RentalContract> findByConvertedFrom_IdAndHost_Id(UUID depositContractId, UUID hostId);

    Page<RentalContract> findAllByHost_Id(UUID hostId, Pageable pageable);

    Page<RentalContract> findAllByCustomer_Id(UUID customerId, Pageable pageable);

    @Query("SELECT DISTINCT rc FROM RentalContract rc " +
           "JOIN FETCH rc.customer c " +
           "LEFT JOIN FETCH rc.tenancies t " +
           "LEFT JOIN FETCH t.room r " +
           "LEFT JOIN FETCH r.floor f " +
           "LEFT JOIN FETCH f.building b " +
           "WHERE rc.host.id = :hostId AND rc.id IN :ids")
    java.util.List<RentalContract> findOverviewByHostIdAndIdIn(
            @Param("hostId") UUID hostId,
            @Param("ids") java.util.Collection<UUID> ids);

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM invoices i
                JOIN billing_periods bp ON bp.id = i.period_id
                JOIN room_tenancies rt ON rt.id = bp.tenancy_id
                WHERE rt.rental_contract_id = :contractId
                  AND bp.to_date >= :today
            )
            """, nativeQuery = true)
    boolean hasCurrentOrFutureInvoice(
            @Param("contractId") UUID contractId,
            @Param("today") LocalDate today);

    @Query(value = "SELECT rc FROM RentalContract rc " +
                   "JOIN FETCH rc.customer c " +
                   "WHERE rc.host.id = :hostId AND rc.status = :status " +
                   "AND rc.endDate >= :today AND rc.endDate <= :targetDate ORDER BY rc.endDate ASC",
           countQuery = "SELECT COUNT(rc) FROM RentalContract rc " +
                        "WHERE rc.host.id = :hostId AND rc.status = :status " +
                        "AND rc.endDate >= :today AND rc.endDate <= :targetDate")
    Page<RentalContract> findExpiringContracts(
            @Param("hostId") UUID hostId,
            @Param("status") RentalStatus status,
            @Param("today") LocalDate today,
            @Param("targetDate") LocalDate targetDate,
            Pageable pageable);

    @Query("SELECT COUNT(rc) FROM RentalContract rc WHERE rc.host.id = :hostId AND rc.status = :status " +
           "AND rc.endDate >= :today AND rc.endDate <= :targetDate")
    long countExpiringContracts(
            @Param("hostId") UUID hostId,
            @Param("status") RentalStatus status,
            @Param("today") LocalDate today,
            @Param("targetDate") LocalDate targetDate);

    @Query("SELECT DISTINCT rc FROM RentalContract rc " +
           "JOIN FETCH rc.customer c " +
           "LEFT JOIN FETCH rc.tenancies t " +
           "LEFT JOIN FETCH t.room r " +
           "LEFT JOIN FETCH r.floor f " +
           "LEFT JOIN FETCH f.building b " +
           "WHERE rc.host.id = :hostId AND rc.status = :status " +
           "ORDER BY rc.startDate ASC, rc.id ASC")
    java.util.List<RentalContract> findActiveContractsForBillingSchedule(
            @Param("hostId") UUID hostId,
            @Param("status") RentalStatus status);

    @Query("SELECT DISTINCT rc FROM RentalContract rc " +
           "JOIN FETCH rc.host h " +
           "JOIN FETCH rc.customer c " +
           "LEFT JOIN FETCH rc.tenancies t " +
           "LEFT JOIN FETCH t.room r " +
           "WHERE rc.host.id IN :hostIds AND rc.status = :status " +
           "ORDER BY rc.startDate ASC, rc.id ASC")
    java.util.List<RentalContract> findActiveContractsByHostIds(
            @Param("hostIds") java.util.Collection<UUID> hostIds,
            @Param("status") RentalStatus status);

    // --- UC64: Contract Expiry Reminder Batch Query ---

    interface ContractExpiryCandidate {
        UUID getContractId();
        String getContractNumber();
        UUID getHostId();
        UUID getHostAccountId();
        String getHostEmail();
        String getHostBusinessName();
        LocalDate getEndDate();
        LocalDate getMaxAmendmentEndDate();
        java.math.BigDecimal getDepositRequired();
        String getCustomerFullName();
        String getRoomCode();
        String getBuildingName();
    }

    @Query(value = """
        select rc.id as "contractId",
               c.contract_number as "contractNumber",
               c.host_id as "hostId",
               h.account_id as "hostAccountId",
               coalesce(nullif(trim(h.business_email), ''), a.login_name) as "hostEmail",
               h.business_name as "hostBusinessName",
               rc.end_date as "endDate",
               (select max(am.new_end_date) from contract_amendments am where am.rental_contract_id = rc.id) as "maxAmendmentEndDate",
               rc.deposit_required as "depositRequired",
               cust.full_name as "customerFullName",
               rt_info.room_code as "roomCode",
               rt_info.building_name as "buildingName"
        from rental_contracts rc
        join contracts c on c.id = rc.id
        join hosts h on h.id = c.host_id
        join accounts a on a.id = h.account_id
        left join customers cust on cust.id = c.customer_id
        left join lateral (
            select r.code as room_code, b.name as building_name
            from room_tenancies t
            join rooms r on r.id = t.room_id
            join floors f on f.id = r.floor_id
            join buildings b on b.id = f.building_id
            where t.rental_contract_id = rc.id
            order by t.to_date desc nulls last, t.created_at desc
            limit 1
        ) rt_info on true
        where rc.status = 'ACTIVE'
          and rc.end_date is not null
        order by rc.id asc
        limit :limit offset :offset
        """, nativeQuery = true)
    java.util.List<ContractExpiryCandidate> findActiveContractExpiryCandidates(
            @Param("limit") int limit,
            @Param("offset") int offset);

    // --- UC65: Billing Due Reminder Batch Query ---

    interface BillingDueCandidate {
        UUID getContractId();
        String getContractNumber();
        UUID getHostId();
        UUID getHostAccountId();
        String getHostEmail();
        LocalDate getStartDate();
        LocalDate getEndDate();
        Integer getBillingAnchor();
        Integer getCycleMonths();
        String getCustomerFullName();
        UUID getTenancyId();
        String getRoomCode();
        String getBuildingName();
    }

    interface PeriodInvoiceStatus {
        UUID getInvoiceId();
        String getLifecycle();
    }

    @Query(value = """
        select rc.id as "contractId",
               c.contract_number as "contractNumber",
               c.host_id as "hostId",
               h.account_id as "hostAccountId",
               coalesce(nullif(trim(h.business_email), ''), a.login_name) as "hostEmail",
               rc.start_date as "startDate",
               rc.end_date as "endDate",
               rc.billing_anchor as "billingAnchor",
               rc.cycle_months as "cycleMonths",
               cust.full_name as "customerFullName",
               rt_info.tenancy_id as "tenancyId",
               rt_info.room_code as "roomCode",
               rt_info.building_name as "buildingName"
        from rental_contracts rc
        join contracts c on c.id = rc.id
        join hosts h on h.id = c.host_id
        join accounts a on a.id = h.account_id
        left join customers cust on cust.id = c.customer_id
        join lateral (
            select t.id as tenancy_id, r.code as room_code, b.name as building_name
            from room_tenancies t
            join rooms r on r.id = t.room_id
            join floors f on f.id = r.floor_id
            join buildings b on b.id = f.building_id
            where t.rental_contract_id = rc.id
              and t.from_date <= :at
              and (t.to_date is null or t.to_date >= :at)
            order by t.from_date desc, t.created_at desc
            limit 1
        ) rt_info on true
        where rc.status = 'ACTIVE'
          and rc.start_date <= :at
          and (rc.end_date is null or rc.end_date >= :at)
        order by rc.id asc
        limit :limit offset :offset
        """, nativeQuery = true)
    java.util.List<BillingDueCandidate> findActiveBillingDueCandidates(
            @Param("at") LocalDate at,
            @Param("limit") int limit,
            @Param("offset") int offset);

    @Query(value = """
        select i.id as "invoiceId", i.lifecycle as "lifecycle"
        from invoices i
        join billing_periods p on p.id = i.period_id
        join room_tenancies t on t.id = p.tenancy_id
        where t.rental_contract_id = :contractId
          and p.cycle_start = :cycleStart
          and i.lifecycle in ('ISSUED', 'DRAFT')
        order by case when i.lifecycle = 'ISSUED' then 0 else 1 end, i.version desc
        limit 1
        """, nativeQuery = true)
    Optional<PeriodInvoiceStatus> findActivePeriodInvoiceStatus(
            @Param("contractId") UUID contractId,
            @Param("cycleStart") LocalDate cycleStart);
}
