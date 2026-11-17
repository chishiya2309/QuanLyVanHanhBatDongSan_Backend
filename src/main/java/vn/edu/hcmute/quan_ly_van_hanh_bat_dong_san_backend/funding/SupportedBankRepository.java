package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding.FundingEntities.Bank;

public interface SupportedBankRepository extends JpaRepository<Bank, String> {
    List<Bank> findAllByOrderByBankCodeAsc();
}
