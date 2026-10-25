package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Service;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.PersonalProfileController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.*;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ProfileArchitectureTest {
    @Test void controllerAndAllUc04ServicesDependOnServiceInterfaces() {
        assertArrayEquals(new Class<?>[]{PersonalProfileService.class}, PersonalProfileController.class.getConstructors()[0].getParameterTypes());
        for (var entry : Map.of(PersonalProfileService.class, PersonalProfileServiceImpl.class,
                ProfileTransactionService.class, ProfileTransactionServiceImpl.class,
                ProfileImageStorageService.class, S3ProfileImageStorageServiceImpl.class).entrySet()) {
            assertTrue(entry.getKey().isInterface());
            assertTrue(entry.getValue().getPackageName().endsWith(".service.impl"));
            assertTrue(entry.getKey().isAssignableFrom(entry.getValue()));
            assertTrue(entry.getValue().isAnnotationPresent(Service.class));
        }
    }
}
