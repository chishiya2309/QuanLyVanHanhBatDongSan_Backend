package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashAttachmentStaging;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CashAttachmentStagingJpaRepository extends JpaRepository<CashAttachmentStaging, UUID> {
    Optional<CashAttachmentStaging> findByIdAndHostId(UUID id, UUID hostId);

    List<CashAttachmentStaging> findAllByHostIdAndIdIn(UUID hostId, Collection<UUID> ids);

    List<CashAttachmentStaging> findAllByCreatedAtBefore(Instant cutoff);
}
