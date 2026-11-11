package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.CustomerServiceImpl;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.CustomerInputValidator;
import java.time.Clock;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerServiceAuthorizationTest {
    private final CustomerRepository customers=mock(CustomerRepository.class);
    private final VehicleRepository vehicles=mock(VehicleRepository.class);
    private final AuthSessionRepository sessions=mock(AuthSessionRepository.class);
    private final CustomerServiceImpl service=new CustomerServiceImpl(customers,vehicles,sessions,mock(CustomerInputValidator.class),Clock.systemUTC());
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void everyOperationRequiresAuthenticationBeforeAccessingBusinessData() { denied(HttpStatus.UNAUTHORIZED); }
    @ParameterizedTest @EnumSource(value=AccountRole.class,names={"ADMIN","CUSTOMER"})
    void everyOperationRejectsNonHostEvenWithHostScope(AccountRole role) {
        identify(role,UUID.randomUUID());
        denied(HttpStatus.FORBIDDEN);
    }
    @Test void everyOperationRejectsMissingHostProfile() {
        identify(AccountRole.HOST,null);
        denied(HttpStatus.FORBIDDEN);
    }
    @Test void fakeHostSessionCannotCallServiceDirectly() {
        identify(AccountRole.HOST,UUID.randomUUID());
        for(var call:calls()) assertEquals(HttpStatus.UNAUTHORIZED,assertThrows(CustomerFailure.class,call::run).getStatus());
        verifyNoInteractions(customers,vehicles);
    }
    private void identify(AccountRole role,UUID host) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionIdentity(UUID.randomUUID(),new Principal(UUID.randomUUID(),role,host,null),"actor"),null,List.of()));
    }
    private List<Runnable> calls() {
        UUID id=UUID.randomUUID(),vehicle=UUID.randomUUID();
        return List.of(()->service.list(new CustomerSearchQuery(0,20,null)),()->service.get(id),()->service.create(null),
                ()->service.update(id,null),()->service.listVehicles(id),()->service.getVehicle(id,vehicle),
                ()->service.createVehicle(id,null),()->service.updateVehicle(id,vehicle,null));
    }
    private void denied(HttpStatus status) {
        for(var call:calls()) assertEquals(status,assertThrows(CustomerFailure.class,call::run).getStatus());
        verifyNoInteractions(customers,vehicles,sessions);
    }
}

