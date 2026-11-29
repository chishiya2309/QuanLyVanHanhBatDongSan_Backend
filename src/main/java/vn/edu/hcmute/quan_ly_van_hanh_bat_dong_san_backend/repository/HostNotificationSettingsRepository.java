package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;

import java.util.UUID;

public interface HostNotificationSettingsRepository extends JpaRepository<HostNotificationSettings, UUID> {
    default HostNotificationSettings getOrDefault(UUID hostId) {
        return findById(hostId).orElseGet(() -> HostNotificationSettings.defaults(hostId));
    }
}
