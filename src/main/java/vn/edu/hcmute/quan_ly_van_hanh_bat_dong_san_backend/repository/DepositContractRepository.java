package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DepositContractRepository extends JpaRepository<DepositContract, UUID>, JpaSpecificationExecutor<DepositContract> {

    @EntityGraph(attributePaths = {"customer", "room.floor.building"})
    List<DepositContract> findByHost_IdAndIdIn(UUID hostId, java.util.Collection<UUID> ids);

    Optional<DepositContract> findByIdAndHost_Id(UUID id, UUID hostId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT dc FROM DepositContract dc WHERE dc.id = :id AND dc.host.id = :hostId")
    Optional<DepositContract> findByIdAndHost_IdForUpdate(@Param("id") UUID id, @Param("hostId") UUID hostId);

    boolean existsByRoom_IdAndStatus(UUID roomId, DepositStatus status);

    @Query("SELECT COUNT(dc) > 0 FROM DepositContract dc " +
           "WHERE dc.room.id = :roomId AND dc.status = 'RESERVED' " +
           "AND dc.moveInDate > :currentEndDate AND dc.moveInDate <= :newEndDate")
    boolean existsConflictingDepositReservation(
            @Param("roomId") UUID roomId,
            @Param("currentEndDate") LocalDate currentEndDate,
            @Param("newEndDate") LocalDate newEndDate);

    @Query("SELECT COUNT(dc) > 0 FROM DepositContract dc " +
           "WHERE dc.room.id = :roomId AND dc.status = 'RESERVED' " +
           "AND dc.moveInDate >= :startDate AND dc.moveInDate <= :endDate")
    boolean existsConflictingDepositReservationInPeriod(
            @Param("roomId") UUID roomId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    List<DepositContract> findAllByHost_IdOrderByCreatedAtDesc(UUID hostId);

    Page<DepositContract> findAllByHost_Id(UUID hostId, Pageable pageable);
}

