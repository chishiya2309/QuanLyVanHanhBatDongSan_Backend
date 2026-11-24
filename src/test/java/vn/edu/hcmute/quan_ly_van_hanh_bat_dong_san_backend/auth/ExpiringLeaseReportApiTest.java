package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ExpiringLeaseReportRepository;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ExpiringLeaseReportApiTest extends OccupancyReportApiTest {
    static final String EXPIRING = "/api/v1/reports/expiring-leases";
    private static final String SETTINGS = "/api/v1/host/settings/expiry-threshold";
    @MockitoSpyBean ExpiringLeaseReportRepository expiringRepository;

    static final LocalDate DAY = LocalDate.of(2026, 10, 21);

    @Test
    void groupsByVietnamCalendarAndKeepsTotalsAcrossPages() throws Exception {
        clock.advance(Duration.ofHours(-7).plusMinutes(2));
        var owner = host();
        var building = building(owner.id());
        for (int offset : List.of(-1, 0, 7, 8, 30, 31, 60, 61)) {
            var room = room(building, 100, false);
            var lease = lease(owner.id(), room, DAY.minusDays(10), DAY.plusDays(offset));
            if (offset == -1) {
                handover(lease.tenancy(), "MOVE_OUT");
                state(room, "OCCUPIED", "VACANT", clock.instant().minusSeconds(120));
            }
        }
        lease(owner.id(), room(building, 100, false), DAY.plusDays(1), DAY.plusDays(10));
        var terminated = lease(owner.id(), room(building, 100, false), DAY.minusDays(2), DAY.plusDays(1));
        jdbc.update("update rental_contracts set status='TERMINATED' where id=?", terminated.contract());

        mvc.perform(get(EXPIRING).cookie(owner.cookie()).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.asOfDate").value(DAY.toString()))
                .andExpect(jsonPath("$.data.kpi.expiringContracts").value(6))
                .andExpect(jsonPath("$.data.kpi.expiringRooms").value(6))
                .andExpect(jsonPath("$.data.kpi.overdueContracts").value(1))
                .andExpect(jsonPath("$.data.expiryGroups[0].items[0].daysRemaining").value(-1))
                .andExpect(jsonPath("$.data.expiryGroups[0].items[0].handoverStatus")
                        .value("Đã bàn giao – Chờ hoàn tất hợp đồng"))
                .andExpect(jsonPath("$.data.expiryGroups[1].total").value(2))
                .andExpect(jsonPath("$.data.expiryGroups[2].total").value(2))
                .andExpect(jsonPath("$.data.expiryGroups[3].total").value(2))
                .andExpect(jsonPath("$.data.page.totalElements").value(7))
                .andExpect(jsonPath("$.data.warnings[0].code").value("VACANT_WITH_ACTIVE_CONTRACT"));
        mvc.perform(get(EXPIRING).cookie(owner.cookie()).param("size", "1").param("sort", "daysRemaining,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiryGroups[3].items[0].daysRemaining").value(60))
                .andExpect(jsonPath("$.data.kpi.expiringContracts").value(6));
        mvc.perform(get(EXPIRING).cookie(owner.cookie())
                        .param("fromDate", DAY.plusDays(61).toString()).param("toDate", DAY.plusDays(61).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiryGroups[3].items[0].daysRemaining").value(61))
                .andExpect(jsonPath("$.data.kpi.overdueContracts").value(0));
        mvc.perform(get(EXPIRING).cookie(owner.cookie())
                        .param("fromDate", DAY.minusDays(1).toString()).param("toDate", DAY.minusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kpi.expiringContracts").value(0))
                .andExpect(jsonPath("$.data.kpi.overdueContracts").value(1));
    }

    @Test
    void validatesFiltersAndProtectsHostConfiguration() throws Exception {
        var owner = host();
        var other = host();
        mvc.perform(get(EXPIRING)).andExpect(status().isUnauthorized());
        mvc.perform(get(SETTINGS).cookie(owner.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiryThresholdDays").value(60))
                .andExpect(jsonPath("$.data.source").value("BACKEND_DEFAULT"));
        for (String value : List.of("0", "366", "1.5", "\"7\"", "null")) {
            updateThreshold(owner, value).andExpect(status().isBadRequest());
        }
        updateThreshold(owner, "7").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("HOST_OVERRIDE"));
        mvc.perform(get(EXPIRING).cookie(owner.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.filter.toDate").value(DAY.plusDays(7).toString()));
        mvc.perform(get(SETTINGS).cookie(other.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiryThresholdDays").value(60));

        mvc.perform(get(EXPIRING).cookie(owner.cookie()).param("fromDate", DAY.toString()))
                .andExpect(status().isBadRequest());
        for (String[] range : List.of(new String[]{"2024-02-30", "2024-03-01"},
                new String[]{"2024-02-29", "2024-02-28"}, new String[]{"2024-02-29", "2025-03-02"})) {
            mvc.perform(get(EXPIRING).cookie(owner.cookie()).param("fromDate", range[0]).param("toDate", range[1]))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get(EXPIRING).cookie(owner.cookie()).param("fromDate", "2024-02-29").param("toDate", "2025-03-01"))
                .andExpect(status().isOk());
        mvc.perform(get(EXPIRING).cookie(owner.cookie()).param("buildingId", building(other.id()).id().toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    void warnsAboutAnOverlapOutsideTheRequestedExpiryRange() throws Exception {
        var owner = host();
        var room = room(building(owner.id()), 100, false);
        lease(owner.id(), room, DAY.minusDays(3), DAY.plusDays(3));
        lease(owner.id(), room, DAY.minusDays(2), DAY.plusDays(70));
        mvc.perform(get(EXPIRING).cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kpi.expiringContracts").value(0))
                .andExpect(jsonPath("$.data.warnings[0].code").value("OVERLAPPING_CONTRACTS"));
    }

    @Test
    void refreshesAfterContractChangesAndReportsQueryFailures() throws Exception {
        var owner = host();
        var room = room(building(owner.id()), 100, false);
        var lease = lease(owner.id(), room, DAY.minusDays(3), DAY.plusDays(3));
        mvc.perform(get(EXPIRING).cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiryGroups[1].items[0].daysRemaining").value(3));

        mvc.perform(CsrfTestClient.protect(mvc,
                        post("/api/v1/rental-contracts/{id}/extend", lease.contract()).cookie(owner.cookie()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newEndDate\":\"" + DAY.plusDays(31) + "\",\"reason\":\"Renewal\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(EXPIRING).cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiryGroups[3].items[0].daysRemaining").value(31))
                .andExpect(jsonPath("$.data.expiryGroups[3].items[0].depositRequired").value(0))
                .andExpect(jsonPath("$.data.expiryGroups[3].items[0].depositHeld").isEmpty());
        org.junit.jupiter.api.Assertions.assertEquals("ACTIVE", jdbc.queryForObject(
                "select status from rental_contracts where id=?", String.class, lease.contract()));
        jdbc.update("update rental_contracts set status='TERMINATED' where id=?", lease.contract());
        mvc.perform(get(EXPIRING).cookie(owner.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.totalElements").value(0));

        doThrow(new DataAccessResourceFailureException("test")).when(expiringRepository)
                .leases(eq(owner.id()), isNull(), isNull(), any(), any(), any(), anyBoolean(), any(), eq(true));
        mvc.perform(get(EXPIRING).cookie(owner.cookie())).andExpect(status().isInternalServerError());
    }

    @Test
    void exposesTenantDetailsOnlyToTheContractHost() throws Exception {
        var owner = host();
        var other = host();
        var lease = lease(owner.id(), room(building(owner.id()), 100, false), DAY.minusDays(3), DAY.plusDays(3));
        jdbc.update("update customers set phone=? where id=(select customer_id from contracts where id=?)",
                "0901234567", lease.contract());
        mvc.perform(get(EXPIRING).cookie(owner.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiryGroups[1].items[0].customerPhone").value("0901234567"));
        mvc.perform(get(EXPIRING).cookie(other.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.totalElements").value(0));
        mvc.perform(get(EXPIRING).with(user("viewer").roles("CUSTOMER"))).andExpect(status().isForbidden());
    }

    private ResultActions updateThreshold(Owner owner, String value) throws Exception {
        return mvc.perform(CsrfTestClient.protect(mvc, put(SETTINGS).cookie(owner.cookie()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"expiryThresholdDays\":" + value + "}"));
    }
}
