package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FieldValidationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.RegistrationPasswordValidator;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.GoogleOnboardingPurpose.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.GOOGLE_PASSWORD_UNCHANGED;

/** Expensive password work happens outside the short, final write transaction. */
@Service
@RequiredArgsConstructor
public class GoogleOnboardingService {
    private final GoogleOnboardingTransactions transactions;
    private final PasswordEncoder encoder;

    public SessionGrant register(UUID id, GoogleRegisterRequest request) {
        RegistrationPasswordValidator.validate(request.password(), request.confirmPassword());
        transactions.prepare(id, REGISTER_HOST);
        String hash = encoder.encode(request.password());
        return transactions.register(id, request, hash);
    }
    public SessionGrant setPassword(UUID id, GooglePasswordRequest request) {
        RegistrationPasswordValidator.validate(request.password(), request.confirmPassword());
        var preparation = transactions.prepare(id, SET_PASSWORD);
        if (encoder.matches(request.password(), preparation.oldHash()))
            throw new FieldValidationException("password", GOOGLE_PASSWORD_UNCHANGED);
        String hash = encoder.encode(request.password());
        return transactions.setPassword(id, hash, preparation);
    }
}
