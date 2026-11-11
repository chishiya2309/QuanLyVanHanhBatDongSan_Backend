package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AvailableCustomerForDepositResponse {
    private UUID id;
    private String fullName;
    private String phone;
    private String email;
    private String identityNo;

    public static AvailableCustomerForDepositResponse from(Customer customer) {
        return AvailableCustomerForDepositResponse.builder()
                .id(customer.getId())
                .fullName(customer.getFullName())
                .phone(customer.getPhone())
                .email(customer.getEmail())
                .identityNo(customer.getIdentityNo())
                .build();
    }
}

