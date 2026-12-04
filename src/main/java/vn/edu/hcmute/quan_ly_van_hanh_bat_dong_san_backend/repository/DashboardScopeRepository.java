package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Area;

import java.util.List;
import java.util.UUID;

public interface DashboardScopeRepository extends Repository<Area, UUID> {

    interface AreaOptionRow {
        UUID getId();
        String getName();
        boolean getActive();
    }

    interface BuildingOptionRow {
        UUID getId();
        UUID getAreaId();
        String getName();
        boolean getActive();
    }

    @Query("""
            SELECT a.id AS id, a.name AS name, a.active AS active
            FROM Area a
            WHERE a.host.id = :hostId
              AND (
                  a.active = true
                  OR EXISTS (
                      SELECT 1 FROM FundingCashEntry ce
                      WHERE ce.hostId = :hostId AND ce.areaId = a.id
                  )
                  OR EXISTS (
                      SELECT 1 FROM Room r
                      JOIN r.floor f
                      JOIN f.building b
                      WHERE b.area.id = a.id
                  )
              )
            ORDER BY a.active DESC, a.name ASC, a.id ASC
            """)
    List<AreaOptionRow> findFilterAreas(@Param("hostId") UUID hostId);

    @Query("""
            SELECT b.id AS id, b.area.id AS areaId, b.name AS name, b.active AS active
            FROM Building b
            JOIN b.area a
            WHERE a.host.id = :hostId
              AND (:areaId IS NULL OR a.id = :areaId)
              AND (
                  b.active = true
                  OR EXISTS (
                      SELECT 1 FROM FundingCashEntry ce
                      WHERE ce.hostId = :hostId AND ce.buildingId = b.id
                  )
                  OR EXISTS (
                      SELECT 1 FROM Room r
                      JOIN r.floor f
                      WHERE f.building.id = b.id
                  )
              )
            ORDER BY b.active DESC, b.name ASC, b.id ASC
            """)
    List<BuildingOptionRow> findFilterBuildings(@Param("hostId") UUID hostId, @Param("areaId") UUID areaId);
}
