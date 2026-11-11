package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;
import java.time.LocalDate;
import java.util.UUID;

public record CustomerResponse(UUID id, String fullName, String phone, String email,
        IdentityType identityType, String identityNo, LocalDate birthDate, String address, String note, Long version) {
    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(customer.getId(), customer.getFullName(), customer.getPhone(), customer.getEmail(),
                customer.getIdentityType(), customer.getIdentityNo(), customer.getBirthDate(),
                customer.getAddress(), customer.getNote(), customer.getVersion());
    }
}
