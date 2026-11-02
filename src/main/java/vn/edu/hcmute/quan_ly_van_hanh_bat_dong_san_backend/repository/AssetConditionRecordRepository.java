package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AssetConditionRecord;
import java.util.UUID;
import java.time.Instant;
import java.util.List;

/** Append and read history only; existing condition records are never edited or deleted. */
public interface AssetConditionRecordRepository extends Repository<AssetConditionRecord, UUID> {
    AssetConditionRecord save(AssetConditionRecord record);

    @Query("""
            select r from AssetConditionRecord r left join fetch r.placement p left join fetch p.room
            where r.asset.id = :assetId and r.asset.host.id = :hostId order by r.recordedAt desc, r.id asc
            """)
    List<AssetConditionRecord> history(@Param("assetId") UUID assetId, @Param("hostId") UUID hostId);

    @Query("""
            select max(r.recordedAt) from AssetConditionRecord r
            where r.asset.id = :assetId and r.asset.host.id = :hostId
            """)
    Instant latestRecordedAt(@Param("assetId") UUID assetId, @Param("hostId") UUID hostId);

    @Query("""
            select max(r.recordedAt) from AssetConditionRecord r where r.placement.id = :placementId
            and r.asset.id = :assetId and r.asset.host.id = :hostId
            """)
    Instant latestAtPlacement(@Param("placementId") UUID placementId, @Param("assetId") UUID assetId,
                              @Param("hostId") UUID hostId);
}
