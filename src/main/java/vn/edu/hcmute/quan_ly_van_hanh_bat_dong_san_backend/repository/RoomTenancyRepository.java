package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomTenancy;

import java.util.List;
import java.util.UUID;

@Repository
public interface RoomTenancyRepository extends JpaRepository<RoomTenancy, UUID> {

    @Query("SELECT COUNT(rt) > 0 FROM RoomTenancy rt WHERE rt.room.id = :roomId AND rt.rentalContract.status = 'ACTIVE'")
    boolean existsActiveTenancyByRoomId(@Param("roomId") UUID roomId);

    List<RoomTenancy> findAllByRentalContract_IdOrderByFromDateAsc(UUID rentalContractId);
}

