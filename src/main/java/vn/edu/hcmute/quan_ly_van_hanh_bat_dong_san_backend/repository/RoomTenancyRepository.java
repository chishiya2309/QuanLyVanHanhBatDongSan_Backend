package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomTenancy;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
public interface RoomTenancyRepository extends JpaRepository<RoomTenancy, UUID> {

    @Query("SELECT COUNT(rt) > 0 FROM RoomTenancy rt " +
           "WHERE rt.room.id = :roomId " +
           "AND rt.rentalContract.status = 'ACTIVE' " +
           "AND (rt.toDate IS NULL OR rt.toDate >= rt.rentalContract.endDate)")
    boolean existsActiveTenancyByRoomId(@Param("roomId") UUID roomId);

    @Query("SELECT COUNT(rt) > 0 FROM RoomTenancy rt " +
           "WHERE rt.room.id = :roomId AND rt.rentalContract.id <> :contractId " +
           "AND rt.rentalContract.status = 'ACTIVE' " +
           "AND rt.fromDate > :currentEndDate AND rt.fromDate <= :newEndDate")
    boolean existsConflictingTenancy(
            @Param("roomId") UUID roomId,
            @Param("contractId") UUID contractId,
            @Param("currentEndDate") LocalDate currentEndDate,
            @Param("newEndDate") LocalDate newEndDate);

    @Query("SELECT COUNT(rt) > 0 FROM RoomTenancy rt " +
           "WHERE rt.room.id = :roomId AND rt.rentalContract.id <> :contractId " +
           "AND rt.rentalContract.status = 'ACTIVE' " +
           "AND rt.fromDate <= :endDate AND (rt.toDate IS NULL OR rt.toDate >= :startDate)")
    boolean existsOverlappingTenancy(
            @Param("roomId") UUID roomId,
            @Param("contractId") UUID contractId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    List<RoomTenancy> findAllByRentalContract_IdOrderByFromDateAsc(UUID rentalContractId);
}

