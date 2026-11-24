package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AssetPlacement;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssetPlacementRepository extends Repository<AssetPlacement, UUID> {
    AssetPlacement save(AssetPlacement placement);
    void flush();

    @Query("""
            select p from AssetPlacement p join fetch p.room where p.asset.id = :assetId
            and p.asset.host.id = :hostId and p.fromAt <= :at and (p.toAt is null or p.toAt > :at)
            """)
    Optional<AssetPlacement> effective(@Param("assetId") UUID assetId, @Param("hostId") UUID hostId,
                                       @Param("at") Instant at);

    @Query("""
            select p from AssetPlacement p join fetch p.room where p.asset.id in :assetIds
            and p.asset.host.id = :hostId and p.fromAt <= :at and (p.toAt is null or p.toAt > :at)
            """)
    List<AssetPlacement> effectiveForAssets(@Param("assetIds") Collection<UUID> assetIds,
                                          @Param("hostId") UUID hostId, @Param("at") Instant at);

    @Query("""
            select p from AssetPlacement p join fetch p.room where p.asset.id = :assetId
            and p.asset.host.id = :hostId order by p.fromAt desc, p.id asc
            """)
    List<AssetPlacement> history(@Param("assetId") UUID assetId, @Param("hostId") UUID hostId);

    // A new open interval [at, infinity) overlaps any interval ending after at (or never ending).
    @Query("""
            select count(p) from AssetPlacement p where p.asset.id = :assetId and p.asset.host.id = :hostId
            and (p.toAt is null or p.toAt > :at) and (:excludedId is null or p.id <> :excludedId)
            """)
    long countOverlappingOpenInterval(@Param("assetId") UUID assetId, @Param("hostId") UUID hostId,
                                     @Param("at") Instant at, @Param("excludedId") UUID excludedId);

    @Query("""
            select max(p.fromAt) from AssetPlacement p where p.asset.id = :assetId and p.asset.host.id = :hostId
            """)
    Instant latestStart(@Param("assetId") UUID assetId, @Param("hostId") UUID hostId);

    @Query("""
            select max(p.toAt) from AssetPlacement p where p.asset.id = :assetId and p.asset.host.id = :hostId
            """)
    Instant latestEnd(@Param("assetId") UUID assetId, @Param("hostId") UUID hostId);

    @Query("""
            select p from AssetPlacement p join fetch p.asset where p.room.id = :roomId
            and p.asset.host.id = :hostId and p.fromAt <= :at and (p.toAt is null or p.toAt > :at)
            order by p.asset.name asc
            """)
    List<AssetPlacement> effectiveForRoom(@Param("roomId") UUID roomId, @Param("hostId") UUID hostId,
                                         @Param("at") Instant at);
}
