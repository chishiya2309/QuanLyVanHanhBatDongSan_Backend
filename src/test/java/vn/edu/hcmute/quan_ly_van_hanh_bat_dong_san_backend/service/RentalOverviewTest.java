package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RentalOverviewTest {

    @Mock
    private NamedParameterJdbcTemplate jdbc;

    @Mock
    private RentalContractRepository contracts;

    @InjectMocks
    private RentalOverview overview;

    @Test
    void search_appliesFocusBuildingPaymentAndSortParameters() {
        UUID hostId = UUID.randomUUID();
        UUID buildingId = UUID.randomUUID();
        Map<String, Object> summary = Map.of(
                "total", 5L,
                "active", 4L,
                "draft", 0L,
                "terminated", 1L,
                "expiring", 2L,
                "overdue", 1L,
                "outstanding", 2L,
                "monthly_rent", new BigDecimal("18000000"),
                "missing", new BigDecimal("9000000")
        );

        when(jdbc.queryForMap(anyString(), anyMap())).thenReturn(summary);
        when(jdbc.queryForList(anyString(), anyMap())).thenReturn(List.of(Map.of("id", buildingId, "name", "Tòa nhà A")));
        doNothing().when(jdbc).query(anyString(), anyMap(), any(RowCallbackHandler.class));

        var filter = new RentalOverview.Filter(
                "Minh", buildingId, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
                "endDate", "unpaid", RentalStatus.ACTIVE, "overdue", "endDate", "asc", 0, 30
        );

        var result = overview.search(hostId, filter);

        assertEquals(1L, result.totalElements());
        assertEquals(1L, result.totalPages());
        assertEquals(30, result.size());
        assertEquals(summary, result.summary());
        assertEquals(1, result.buildings().size());
        assertTrue(result.content().isEmpty());
        verify(contracts, never()).findOverviewByHostIdAndIdIn(any(), any());

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sqlCaptor.capture(), anyMap(), any(RowCallbackHandler.class));
        String querySql = sqlCaptor.getValue();
        assertTrue(querySql.contains("WHERE overdue"));
        assertTrue(querySql.contains("ORDER BY end_date ASC"));
        assertTrue(querySql.contains("f.building_id = :building"));
        assertTrue(querySql.contains("deposit_required > 0 AND received = 0 AND refunded = 0"));
    }
}
