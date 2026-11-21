package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RoomRepository extends JpaRepository<Room, UUID> {

    boolean existsByFloorIdAndCodeIgnoreCase(UUID floorId, String code);

    boolean existsByFloorIdAndCodeIgnoreCaseAndIdNot(UUID floorId, String code, UUID id);

    @Query("SELECT COUNT(r) FROM Room r WHERE r.floor.building.area.host.id = :hostId")
    long countByHostId(@Param("hostId") UUID hostId);

    long countByFloor_Building_Area_Host_Id(UUID hostId);

    List<Room> findAllByFloor_Building_IdOrderByFloor_LevelAscCodeAsc(UUID buildingId);

    @Query("""
        select r from Room r join fetch r.floor f join fetch f.building b join fetch b.area a
        where b.id=:buildingId and a.host.id=:hostId and r.id<>:sourceRoomId
        order by f.level,r.code,r.id
        """)
    List<Room> findPaymentPolicyTargets(UUID hostId, UUID buildingId, UUID sourceRoomId);

    // Keep ownership joins in a subquery so PostgreSQL locks only the outer room row.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select r from Room r where r.id=:roomId and exists (
            select owned.id from Room owned join owned.floor f join f.building b join b.area a
            where owned.id=r.id and a.host.id=:hostId)
        """)
    Optional<Room> lockPaymentPolicyRoom(UUID roomId, UUID hostId);

    List<Room> findAllByFloorIdOrderByCodeAsc(UUID floorId);

    Optional<Room> findByIdAndFloor_Building_Area_Host_Id(UUID id, UUID hostId);

    Optional<Room> findByIdAndFloor_Building_Id(UUID id, UUID buildingId);

    Optional<Room> findByIdAndFloor_Building_IdAndFloor_Building_Area_Host_Id(UUID id, UUID buildingId, UUID hostId);

    @Query("SELECT r FROM Room r WHERE r.id = :id AND r.floor.building.area.host.id = :hostId")
    Optional<Room> findByIdAndHostId(@Param("id") UUID id, @Param("hostId") UUID hostId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Room r WHERE r.id = :roomId AND r.floor.building.area.host.id = :hostId")
    Optional<Room> findByIdAndHostIdForUpdate(@Param("roomId") UUID roomId, @Param("hostId") UUID hostId);

    @Query("""
        SELECT r FROM Room r
        JOIN FETCH r.floor f
        JOIN FETCH f.building b
        JOIN FETCH b.area a
        WHERE r.id = :id AND a.host.id = :hostId
    """)
    Optional<Room> findByIdAndHostIdWithHierarchy(@Param("id") UUID id, @Param("hostId") UUID hostId);

    @Query("""
        SELECT r FROM Room r
        JOIN FETCH r.floor f
        JOIN FETCH f.building b
        JOIN FETCH b.area a
        WHERE a.host.id = :hostId
          AND (:areaId IS NULL OR a.id = :areaId)
          AND (:buildingId IS NULL OR b.id = :buildingId)
          AND (:floorId IS NULL OR f.id = :floorId)
          AND (:keyword IS NULL OR :keyword = ''
               OR LOWER(r.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(r.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY b.name ASC, f.level ASC, r.code ASC
    """)
    List<Room> searchRooms(
            @Param("hostId") UUID hostId,
            @Param("areaId") UUID areaId,
            @Param("buildingId") UUID buildingId,
            @Param("floorId") UUID floorId,
            @Param("keyword") String keyword
    );
}
