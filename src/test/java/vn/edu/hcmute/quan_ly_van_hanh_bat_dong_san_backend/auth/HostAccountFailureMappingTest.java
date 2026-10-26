package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.TransactionSystemException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.HostAccountManagementController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.GlobalExceptionHandling;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.HostAccountCacheControlFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAccountManagementService;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountRoutes.BASE;

class HostAccountFailureMappingTest {
    private static final String PRIVATE = "private-password-hash-token";

    @ParameterizedTest @ValueSource(strings = {"list", "detail", "lock", "unlock"})
    void persistenceAndCommitFailuresUseOperationSpecific500WithoutLeakingDetails(String action) throws Exception {
        for (RuntimeException failure : new RuntimeException[]{new DataIntegrityViolationException(PRIVATE),
                new TransactionSystemException(PRIVATE)}) {
            var service = mock(HostAccountManagementService.class);
            var accountId = UUID.randomUUID();
            var path = BASE + "/" + accountId;
            String message = switch (action) {
                case "list" -> { when(service.listHosts()).thenThrow(failure); yield LIST_FAILURE; }
                case "detail" -> { when(service.getHost(accountId)).thenThrow(failure); yield DETAIL_FAILURE; }
                case "lock" -> { doThrow(failure).when(service).lockHost(accountId); yield LOCK_FAILURE; }
                default -> { doThrow(failure).when(service).unlockHost(accountId); yield UNLOCK_FAILURE; }
            };
            MockMvc mvc = MockMvcBuilders.standaloneSetup(new HostAccountManagementController(service))
                    .setControllerAdvice(new GlobalExceptionHandling()).addFilters(new HostAccountCacheControlFilter()).build();
            var request = switch (action) {
                case "list" -> get(BASE);
                case "detail" -> get(path);
                case "lock" -> patch(path + "/lock");
                default -> patch(path + "/unlock");
            };
            var result = mvc.perform(request).andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.message").value(message))
                    .andExpect(jsonPath("$.fieldErrors").isEmpty())
                    .andExpect(header().string("Cache-Control", "no-store")).andReturn();
            assertFalse(result.getResponse().getContentAsString().contains(PRIVATE));
        }
    }
}
