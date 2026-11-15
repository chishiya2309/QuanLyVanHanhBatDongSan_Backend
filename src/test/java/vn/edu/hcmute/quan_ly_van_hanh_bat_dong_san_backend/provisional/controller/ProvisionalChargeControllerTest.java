package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.controller;

import org.junit.jupiter.api.*;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.ProvisionalSummaryStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.service.ProvisionalChargeService;
import java.time.*;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.ProvisionalFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProvisionalChargeControllerTest {
    ProvisionalChargeService service=mock(ProvisionalChargeService.class);
    MockMvc mvc;
    final String base="/api/v1/provisional-charges/host/periods";
    @BeforeEach void setup() {
        mvc=MockMvcBuilders.standaloneSetup(new HostProvisionalChargeController(service),new CustomerProvisionalChargeController(service))
                .setControllerAdvice(new ProvisionalChargeExceptionHandler(Clock.fixed(Instant.parse("2026-11-15T00:00:00Z"),ZoneOffset.UTC))).build();
    }
    ProvisionalChargeDetailResponse detail() {
        var p=period();
        return new ProvisionalChargeDetailResponse(p.id(),p.roomId(),p.roomCode(),p.buildingName(),p.fromDate(),p.toDate(),p.cycleStart(),
                p.cycleEnd(),"OPEN",null,p.contractId(),p.tenancyId(),p.tenancyFrom(),null,List.of(),
                new ProvisionalSummaryDto(ProvisionalSummaryStatus.EMPTY,"Không có khoản dịch vụ/phí trong kỳ đã chọn",0L,0,0),"abc",false);
    }
    @Test void detailReturnsEmptyCodeNullableInvoiceAndQuotedEtag() throws Exception {
        when(service.getHostProvisionalDetail(PERIOD)).thenReturn(detail());
        mvc.perform(get(base+"/"+PERIOD)).andExpect(status().isOk()).andExpect(header().string("ETag","\"abc\""))
                .andExpect(jsonPath("$.code").value("NO_APPLICABLE_CHARGES")).andExpect(jsonPath("$.data.invoiceStatus").isEmpty())
                .andExpect(jsonPath("$.data.isStale").value(false)).andExpect(jsonPath("$.data.summary.status").value("EMPTY"));
    }
    @Test void conditionalGetAcceptsWeakTagsListsAndWildcard() throws Exception {
        when(service.getHostProvisionalDetail(PERIOD)).thenReturn(detail());
        for(var token:List.of("\"abc\"","W/\"abc\"","\"other\", \"abc\"","*"))
            mvc.perform(get(base+"/"+PERIOD).header("If-None-Match",token)).andExpect(status().isNotModified()).andExpect(content().string(""));
        verify(service,times(4)).getHostProvisionalDetail(PERIOD);
    }
    @Test void oldClientTokenReturnsFreshDetailInsteadOf409() throws Exception {
        when(service.getHostProvisionalDetail(PERIOD)).thenReturn(detail());
        mvc.perform(get(base+"/"+PERIOD).header("If-None-Match","\"old\"")).andExpect(status().isOk()).andExpect(jsonPath("$.data.concurrencyToken").value("abc"));
    }
    @Test void failureWithPreviousTokenMarksStaleButContainsNoOldData() throws Exception {
        when(service.getHostProvisionalDetail(PERIOD)).thenThrow(new DataAccessResourceFailureException("sensitive database details"));
        mvc.perform(get(base+"/"+PERIOD)).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("DATA_ACCESS_ERROR"));
        var result=mvc.perform(get(base+"/"+PERIOD).header("If-None-Match","\"abc\"")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("RELOAD_FAILED_KEEPING_STALE")).andExpect(jsonPath("$.isStale").value(true))
                .andExpect(header().string("Cache-Control","no-store")).andReturn();
        assertFalse(result.getResponse().getContentAsString().contains("sensitive"));
    }
    @Test void invalidUuidIs400AndMissingPeriodIs404() throws Exception {
        mvc.perform(get(base+"/not-a-uuid")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MISSING_CONTEXT_FIELDS"));
        when(service.getHostProvisionalDetail(PERIOD)).thenThrow(ProvisionalChargeException.missing());
        mvc.perform(get(base+"/"+PERIOD)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PERIOD_NOT_FOUND"));
    }
    @Test void bothListEndpointsPreserveArrayContractAndBusinessCode() throws Exception {
        when(service.getHostUnclosedPeriods()).thenReturn(new ProvisionalPeriodListResult(List.of(),"NO_UNCLOSED_PERIODS","Không có kỳ tạm tính phù hợp"));
        when(service.getCustomerUnclosedPeriods()).thenReturn(new ProvisionalPeriodListResult(List.of(),"NO_ACTIVE_TENANCY","Không có lượt thuê đang diễn ra để xem tạm tính"));
        mvc.perform(get(base)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray()).andExpect(jsonPath("$.code").value("NO_UNCLOSED_PERIODS"));
        mvc.perform(get(base.replace("/host/","/customer/"))).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NO_ACTIVE_TENANCY"));
    }
    @Test void revokedAccessCannotBeConvertedTo304() throws Exception {
        when(service.getHostProvisionalDetail(PERIOD)).thenThrow(ProvisionalChargeException.denied());
        mvc.perform(get(base+"/"+PERIOD).header("If-None-Match","\"abc\"")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.isStale").value(false)).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}
