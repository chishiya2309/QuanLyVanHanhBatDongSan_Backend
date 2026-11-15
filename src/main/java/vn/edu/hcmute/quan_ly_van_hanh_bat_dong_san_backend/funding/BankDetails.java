package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import jakarta.persistence.*;
import lombok.*;

/** Owned value: never shared with an invoice's recipient snapshot. */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@EqualsAndHashCode
public class BankDetails {
    @Column(name = "bank_code", length = 30) private String bankCode;
    @Column(name = "account_number", length = 25) private String accountNumber;
    @Column(name = "account_holder", length = 255) private String accountHolder;
}
