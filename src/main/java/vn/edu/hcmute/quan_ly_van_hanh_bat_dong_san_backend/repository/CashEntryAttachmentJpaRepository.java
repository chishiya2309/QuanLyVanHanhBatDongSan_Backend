package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntryAttachment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CashEntryAttachmentJpaRepository extends JpaRepository<CashEntryAttachment, UUID> {
    List<CashEntryAttachment> findByHostIdAndEntryIdOrderByCreatedAtAsc(UUID hostId, UUID entryId);

    Optional<CashEntryAttachment> findByIdAndEntryIdAndHostId(UUID id, UUID entryId, UUID hostId);

    @Query("""
            SELECT a.entryId, COUNT(a)
            FROM CashEntryAttachment a
            WHERE a.hostId = :hostId AND a.entryId IN :entryIds
            GROUP BY a.entryId
            """)
    List<Object[]> countByEntryIds(@Param("hostId") UUID hostId, @Param("entryIds") Collection<UUID> entryIds);
}
