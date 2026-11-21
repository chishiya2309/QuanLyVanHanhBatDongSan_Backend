package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.SupportedBank;

public interface SupportedBankRepository extends JpaRepository<SupportedBank, String> {
    interface Summary {
        String getBankCode();
        String getName();
    }
    List<Summary> findAllByOrderByBankCodeAsc();
}
