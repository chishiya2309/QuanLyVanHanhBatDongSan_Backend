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
}
