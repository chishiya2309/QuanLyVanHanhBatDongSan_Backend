package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PasswordChange;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PasswordReset;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ProfileInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Registration;

import java.util.List;
import java.util.UUID;

/**
 * Các thao tác tài khoản. Các lớp hiện thực cần kiểm tra/băm
 * mật khẩu, kiểm soát phạm vi truy cập theo danh tính đã xác thực và tạo
 * tài khoản cùng hồ sơ tương ứng với vai trò trong cùng một giao dịch.
 * ADMIN không có hồ sơ; HOST và CUSTOMER có đúng một hồ sơ tương ứng.
 * Các ràng buộc giữa nhiều bảng cũng cần được bảo đảm ở cấp cơ sở dữ liệu
 * khi triển khai chức năng lưu trữ.
 *
 */
public interface AuthService {
    Host registerHost(Registration cmd);

    /** Links an account to the existing customer in the authenticated Host scope. */
    Account provisionCustomerAccount(UUID customerId, Registration cmd);

    /** Checks the old password and changes the authenticated account's password. */
    void changePassword(PasswordChange cmd);

    /** Selects the account by loginName and sends reset instructions to its email. */
    void requestReset(String loginName);

    /** Validates and consumes a one-time reset token; stores only its hash. */
    void reset(PasswordReset cmd);

    void updateProfile(ProfileInfo info);

    /** ADMIN manages HOST status; a HOST manages its own CUSTOMER accounts. */
    void setAccountStatus(UUID id, AccountStatus status);

    /** Requires ADMIN privileges. */
    List<Host> listHosts();

    /** Returns only the authenticated account represented by p. */
    Account profile(Principal p);
}
