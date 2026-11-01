package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStateRecord;

import java.util.List;
import java.util.UUID;

@Repository
public interface RoomStateRecordRepository extends JpaRepository<RoomStateRecord, UUID> {

    @Query("SELECT r FROM RoomStateRecord r LEFT JOIN FETCH r.actorAccount WHERE r.room.id = :roomId ORDER BY r.changedAt DESC")
    List<RoomStateRecord> findAllByRoomIdOrderByChangedAtDesc(@Param("roomId") UUID roomId);
}

