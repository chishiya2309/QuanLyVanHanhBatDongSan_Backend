package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PlatformSetting;

import java.util.List;

public interface PlatformSettingRepository extends JpaRepository<PlatformSetting, String> {
    List<PlatformSetting> findAllByOrderBySettingKeyAsc();
}
