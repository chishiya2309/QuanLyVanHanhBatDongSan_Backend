package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/** Exact, non-negative VND amounts. No implicit rounding or floating point. */
public record Money(BigDecimal amount) {
    public Money {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() < 0 || (amount.signum() != 0
                && ((long) amount.precision() - amount.scale() > 19 || amount.stripTrailingZeros().scale() > 0)))
            throw new IllegalArgumentException("Invalid VND amount");
        amount = amount.setScale(0, RoundingMode.UNNECESSARY);
    }

    public Currency currency() { return Currency.getInstance("VND"); }
}
