package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutoDraftJobRun;

import java.util.UUID;

public interface AutoDraftJobRunRepository extends JpaRepository<AutoDraftJobRun, UUID> {
    Page<AutoDraftJobRun> findAllByOrderByStartedAtDesc(Pageable pageable);
}
