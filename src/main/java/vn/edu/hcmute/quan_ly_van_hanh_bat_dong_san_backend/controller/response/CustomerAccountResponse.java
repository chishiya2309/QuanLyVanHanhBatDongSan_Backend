package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;

import java.time.Instant;
import java.util.UUID;

public record CustomerAccountResponse(
    UUID customerId,
    boolean hasAccount,
    UUID accountId,
    String loginName,
    AccountRole role,
    AccountStatus status,
    Instant createdAt,
    Long customerVersion
) {
    public static CustomerAccountResponse from(Customer customer) {
        Account account = customer.getAccount();
        if (account == null) {
            return new CustomerAccountResponse(
                customer.getId(),
                false,
                null,
                null,
                null,
                null,
                null,
                customer.getVersion()
            );
        }
        return new CustomerAccountResponse(
            customer.getId(),
            true,
            account.getId(),
            account.getLoginName(),
            account.getRole(),
            account.getStatus(),
            account.getCreatedAt(),
            customer.getVersion()
        );
    }
}
