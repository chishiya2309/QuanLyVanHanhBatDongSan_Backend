package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DashboardDebtRepositoryContractTest {

    @Test
    @DisplayName("UC31_FUNC_005: Chỉ cộng phần còn thiếu của PARTIALLY_PAID và toàn bộ UNPAID, bỏ qua PAID")
    void summarizeContractDebt_extractsOnlyUnpaidAndPartiallyPaidRemaining() {
        EntityManager em = mock(EntityManager.class);
        Query query = mock(Query.class);
        ObjectMapper objectMapper = new ObjectMapper();
        DashboardDebtRepository repo = new DashboardDebtRepository(em, objectMapper);

        UUID hostId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();

        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(eq("hostId"), eq(hostId))).thenReturn(query);
        when(query.setParameter(eq("rentalContractId"), eq(contractId))).thenReturn(query);

        UUID paidId = UUID.randomUUID();
        UUID partialId = UUID.randomUUID();
        UUID unpaidId = UUID.randomUUID();

        // SQL đã lọc i.lifecycle = 'ISSUED' nên hóa đơn CANCELLED/VOID không được trả về.
        List<Object[]> rows = List.of(
                new Object[] {
                        paidId, "INV-001",
                        Date.valueOf(LocalDate.of(2026, 9, 1)), Date.valueOf(LocalDate.of(2026, 9, 30)),
                        Date.valueOf(LocalDate.of(2026, 10, 5)),
                        "{\"total\": 4500000}", new BigDecimal("4500000")
                },
                new Object[] {
                        partialId, "INV-002",
                        Date.valueOf(LocalDate.of(2026, 10, 1)), Date.valueOf(LocalDate.of(2026, 10, 31)),
                        Date.valueOf(LocalDate.of(2026, 11, 5)),
                        "{\"total\": 4500000}", new BigDecimal("2000000")
                },
                new Object[] {
                        unpaidId, "INV-003",
                        Date.valueOf(LocalDate.of(2026, 11, 1)), Date.valueOf(LocalDate.of(2026, 11, 30)),
                        Date.valueOf(LocalDate.of(2026, 12, 5)),
                        "{\"total\": 650000}", BigDecimal.ZERO
                }
        );
        when(query.getResultList()).thenReturn(rows);

        var summary = repo.summarizeContractDebt(hostId, contractId);

        assertEquals(new BigDecimal("3150000"), summary.totalDebt());
        assertEquals(2, summary.unpaidInvoices().size());

        var invPartial = summary.unpaidInvoices().get(0);
        assertEquals("INV-002", invPartial.getInvoiceNumber());
        assertEquals("PARTIALLY_PAID", invPartial.getPaymentStatus());
        assertEquals(new BigDecimal("2500000"), invPartial.getRemainingAmount());

        var invUnpaid = summary.unpaidInvoices().get(1);
        assertEquals("INV-003", invUnpaid.getInvoiceNumber());
        assertEquals("UNPAID", invUnpaid.getPaymentStatus());
        assertEquals(new BigDecimal("650000"), invUnpaid.getRemainingAmount());

        verify(em).createNativeQuery(org.mockito.ArgumentMatchers.contains("i.lifecycle = 'ISSUED'"));
    }

    @Test
    @DisplayName("UC31_FUNC_006: Tính đúng tiền cọc thực tế đang giữ (thu 1 phần hoặc 0 đ)")
    void calculateActualDepositHeld_returnsActualCollectedOrZero() {
        EntityManager em = mock(EntityManager.class);
        Query query = mock(Query.class);
        DashboardDebtRepository repo = new DashboardDebtRepository(em, new ObjectMapper());

        UUID hostId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();

        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(eq("hostId"), eq(hostId))).thenReturn(query);
        when(query.setParameter(eq("rentalContractId"), eq(contractId))).thenReturn(query);
        when(query.setParameter(eq("depositId"), eq(null))).thenReturn(query);

        when(query.getSingleResult()).thenReturn(new BigDecimal("2000000"));
        assertEquals(new BigDecimal("2000000"), repo.calculateActualDepositHeld(hostId, contractId, null));

        when(query.getSingleResult()).thenReturn(BigDecimal.ZERO);
        assertEquals(BigDecimal.ZERO, repo.calculateActualDepositHeld(hostId, contractId, null));
    }
}
