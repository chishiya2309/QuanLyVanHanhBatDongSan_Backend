package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ProfileInfo;

final class ModelFixtures {
    private ModelFixtures() {
    }

    static Account account(AccountRole role, String loginName) {
        return new Account(loginName, "encoded-test-hash", role,
                new ProfileInfo("Account Name", null, "account@example.com", null, null));
    }

    static Host host(String loginName) {
        return new Host(account(AccountRole.HOST, loginName),
                new BrandInfo("Rental Business", null, null, null, null));
    }

    static CustomerInfo customerInfo(String fullName) {
        return new CustomerInfo(fullName, null, null, null, null, null, null, null);
    }
}
