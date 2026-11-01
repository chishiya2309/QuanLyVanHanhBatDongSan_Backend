package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Asset;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface AssetRepository extends JpaRepository<Asset, UUID> {
    Page<Asset> findAllByHostId(UUID hostId, Pageable pageable);
    long countByHostId(UUID hostId);

    @Query("""
            select a from Asset a where a.host.id = :hostId
              and (lower(a.name) like :pattern escape '!' or lower(a.note) like :pattern escape '!')
            """)
    Page<Asset> search(@Param("hostId") UUID hostId, @Param("pattern") String pattern, Pageable pageable);

    @Query("""
            select count(a) from Asset a where a.host.id = :hostId
              and (lower(a.name) like :pattern escape '!' or lower(a.note) like :pattern escape '!')
            """)
    long countSearch(@Param("hostId") UUID hostId, @Param("pattern") String pattern);

    // PostgreSQL accepts bigint offsets; JPA's setFirstResult only accepts int.
    @Query(value = """
            select a.* from assets a where a.host_id = :hostId
              and (cast(:pattern as varchar) is null or lower(a.name) like :pattern escape '!'
                   or lower(a.note) like :pattern escape '!')
            order by a.created_at desc, a.id asc limit :size offset :offset
            """, nativeQuery = true)
    List<Asset> largeOffsetWindow(@Param("hostId") UUID hostId, @Param("pattern") String pattern,
                                  @Param("size") int size, @Param("offset") long offset);

    Optional<Asset> findByIdAndHostId(UUID id, UUID hostId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Asset a where a.id = :id and a.host.id = :hostId")
    Optional<Asset> lockByIdAndHostId(@Param("id") UUID id, @Param("hostId") UUID hostId);
}
