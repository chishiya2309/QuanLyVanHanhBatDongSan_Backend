package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotification;

import java.time.LocalDate;
import java.util.UUID;

public interface HostNotificationRepository extends JpaRepository<HostNotification, UUID> {
    Page<HostNotification> findAllByHostIdOrderByCreatedAtDescIdDesc(UUID hostId, Pageable pageable);

    boolean existsByHostIdAndTypeAndRunDateAndSummaryHash(
            UUID hostId,
            String type,
            LocalDate runDate,
            String summaryHash
    );

    @Modifying
    @Query("update HostNotification n set n.read = true where n.id = :id and n.hostId = :hostId")
    int markAsRead(@Param("id") UUID id, @Param("hostId") UUID hostId);
}
