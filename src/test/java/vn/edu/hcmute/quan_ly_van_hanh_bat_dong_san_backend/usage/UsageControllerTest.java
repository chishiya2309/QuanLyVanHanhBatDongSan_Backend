package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UsageControllerTest {
    private final UsageService service = mock(UsageService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new UsageController(service))
            .setControllerAdvice(new UsageExceptionHandling(Clock.systemUTC())).build();
    private static final String CONTEXT = "/api/v1/billing-periods/{periodId}/usage-context";

    @Test
    void malformedRequestsNeverReachService() throws Exception {
        mvc.perform(get(CONTEXT, "invalid")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/service-usages/quantity")
                .contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void distinguishesExpiredSessionAccessDenialAndLockConflict() throws Exception {
        UUID period = UUID.randomUUID();
        when(service.getContext(period))
                .thenThrow(new UsageFailure(HttpStatus.UNAUTHORIZED, "EXPIRED", "Session expired"))
                .thenThrow(new AccessDeniedException("Wrong role"))
                .thenThrow(new PessimisticLockingFailureException("Concurrent update"));
        mvc.perform(get(CONTEXT, period)).andExpect(status().isUnauthorized());
        mvc.perform(get(CONTEXT, period)).andExpect(status().isForbidden());
        mvc.perform(get(CONTEXT, period)).andExpect(status().isConflict());
    }
}
