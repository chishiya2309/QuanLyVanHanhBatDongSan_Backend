package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.HostRegistrationRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostRegistrationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAccountCreator;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.RegistrationPasswordValidator;

@Service
@RequiredArgsConstructor
public class HostRegistrationServiceImpl implements HostRegistrationService {
    private final HostAccountCreator creator;
    private final PasswordEncoder passwordEncoder;

    @Override @Transactional(rollbackFor = Exception.class)
    public void register(HostRegistrationRequest request) {
        RegistrationPasswordValidator.validate(request.password(), request.confirmPassword());
        creator.create(request.email(), request.fullName(), request.phoneNumber(), passwordEncoder.encode(request.password()));
    }
}
