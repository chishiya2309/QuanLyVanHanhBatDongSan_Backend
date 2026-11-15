package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsageServiceTest {

    @Mock
    private UsageAccess access;

    @Mock
    private UsageRepository repo;

    @Mock
    private UsageQueries queries;

    @Mock
    private Clock clock;

    @InjectMocks
    private UsageService service;

    private final UUID hostId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final UUID periodId = UUID.randomUUID();
    private final UUID roomId = UUID.randomUUID();
    private final UUID tenancyId = UUID.randomUUID();
    private final UUID roomServiceId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-11-15T07:00:00Z");

    @BeforeEach
    void setUp() {
        lenient().when(clock.instant()).thenReturn(now);
        lenient().when(clock.getZone()).thenReturn(ZoneId.of("Asia/Ho_Chi_Minh"));
        lenient().when(access.require()).thenReturn(new UsageAccess.Actor(hostId, accountId));
    }

    private UsageRepository.LockedPeriod createLockedPeriod(String status) {
        return new UsageRepository.LockedPeriod(
            periodId,
            status,
            tenancyId,
            roomId,
            hostId,
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 12, 1),
            1L
        );
    }

    @Test
    @DisplayName("Luồng chính: Ghi số lượng dịch vụ QUANTITY thành công")
    void recordQuantity_Success() {
        when(repo.lockPeriodForUpdate(periodId)).thenReturn(Optional.of(createLockedPeriod("OPEN")));
        when(repo.getInvoiceLifecycle(periodId)).thenReturn(Optional.of("DRAFT"));
        when(repo.getServiceConfigInfo(roomServiceId)).thenReturn(Optional.of(
            new UsageRepository.ServiceConfigInfo(roomServiceId, roomId, UUID.randomUUID(), "Giữ xe máy", "QUANTITY", "chiếc", hostId)
        ));
        when(repo.hasServiceUsage(periodId, roomServiceId)).thenReturn(false);

        var request = new UsageRequests.RecordQuantity(periodId, roomServiceId, new BigDecimal("2.5"), null);
        var response = service.recordQuantity(request);

        assertNotNull(response);
        assertEquals(periodId, response.periodId());
        assertEquals(roomServiceId, response.roomServiceId());
        assertEquals(new BigDecimal("2.5"), response.quantity());
        assertNull(response.manualAmount());
        assertEquals(now, response.recordedAt());

        verify(repo).insertServiceUsage(any(UUID.class), eq(periodId), eq(roomServiceId), eq(new BigDecimal("2.5")), isNull(), eq(accountId), eq(now));
    }

    @Test
    @DisplayName("Ghi nhận số lượng 0 là hợp lệ khi được nhập chủ động")
    void recordQuantity_ZeroIsValid() {
        when(repo.lockPeriodForUpdate(periodId)).thenReturn(Optional.of(createLockedPeriod("OPEN")));
        when(repo.getInvoiceLifecycle(periodId)).thenReturn(Optional.empty());
        when(repo.getServiceConfigInfo(roomServiceId)).thenReturn(Optional.of(
            new UsageRepository.ServiceConfigInfo(roomServiceId, roomId, UUID.randomUUID(), "Giữ xe máy", "QUANTITY", "chiếc", hostId)
        ));
        when(repo.hasServiceUsage(periodId, roomServiceId)).thenReturn(false);

        var request = new UsageRequests.RecordQuantity(periodId, roomServiceId, BigDecimal.ZERO, null);
        var response = service.recordQuantity(request);

        assertNotNull(response);
        assertEquals(BigDecimal.ZERO, response.quantity());
    }

    @Test
    @DisplayName("Từ chối khi số lượng âm (HTTP 400 INVALID_QUANTITY)")
    void recordQuantity_Fails_WhenNegative() {
        var request = new UsageRequests.RecordQuantity(periodId, roomServiceId, new BigDecimal("-1.0"), null);
        var ex = assertThrows(UsageFailure.class, () -> service.recordQuantity(request));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_QUANTITY", ex.getCode());
    }

    @Test
    @DisplayName("Từ chối khi đã có ServiceUsage cho cặp kỳ–dịch vụ (HTTP 409 SERVICE_USAGE_ALREADY_EXISTS)")
    void recordQuantity_Fails_WhenAlreadyExists() {
        when(repo.lockPeriodForUpdate(periodId)).thenReturn(Optional.of(createLockedPeriod("OPEN")));
        when(repo.getInvoiceLifecycle(periodId)).thenReturn(Optional.of("DRAFT"));
        when(repo.getServiceConfigInfo(roomServiceId)).thenReturn(Optional.of(
            new UsageRepository.ServiceConfigInfo(roomServiceId, roomId, UUID.randomUUID(), "Giữ xe máy", "QUANTITY", "chiếc", hostId)
        ));
        when(repo.hasServiceUsage(periodId, roomServiceId)).thenReturn(true);

        var request = new UsageRequests.RecordQuantity(periodId, roomServiceId, new BigDecimal("2"), null);
        var ex = assertThrows(UsageFailure.class, () -> service.recordQuantity(request));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("SERVICE_USAGE_ALREADY_EXISTS", ex.getCode());
    }

    @Test
    @DisplayName("Từ chối khi kỳ đã SEALED (HTTP 409 PERIOD_SEALED_OR_INVOICE_ISSUED)")
    void recordQuantity_Fails_WhenPeriodSealed() {
        when(repo.lockPeriodForUpdate(periodId)).thenReturn(Optional.of(createLockedPeriod("SEALED")));

        var request = new UsageRequests.RecordQuantity(periodId, roomServiceId, new BigDecimal("2"), null);
        var ex = assertThrows(UsageFailure.class, () -> service.recordQuantity(request));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("PERIOD_SEALED_OR_INVOICE_ISSUED", ex.getCode());
    }

    @Test
    @DisplayName("Từ chối khi hóa đơn đã ISSUED (HTTP 409 PERIOD_SEALED_OR_INVOICE_ISSUED)")
    void recordQuantity_Fails_WhenInvoiceIssued() {
        when(repo.lockPeriodForUpdate(periodId)).thenReturn(Optional.of(createLockedPeriod("OPEN")));
        when(repo.getInvoiceLifecycle(periodId)).thenReturn(Optional.of("ISSUED"));

        var request = new UsageRequests.RecordQuantity(periodId, roomServiceId, new BigDecimal("2"), null);
        var ex = assertThrows(UsageFailure.class, () -> service.recordQuantity(request));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("PERIOD_SEALED_OR_INVOICE_ISSUED", ex.getCode());
    }

    @Test
    @DisplayName("Luồng 3a: Ghi phí thực tế dịch vụ CUSTOM thành công")
    void recordCustomFee_Success() {
        when(repo.lockPeriodForUpdate(periodId)).thenReturn(Optional.of(createLockedPeriod("OPEN")));
        when(repo.getInvoiceLifecycle(periodId)).thenReturn(Optional.empty());
        when(repo.getServiceConfigInfo(roomServiceId)).thenReturn(Optional.of(
            new UsageRepository.ServiceConfigInfo(roomServiceId, roomId, UUID.randomUUID(), "Vệ sinh theo yêu cầu", "CUSTOM", "lần", hostId)
        ));
        when(repo.hasServiceUsage(periodId, roomServiceId)).thenReturn(false);
        when(repo.hasMatchingAdjustmentFee(periodId, "Vệ sinh theo yêu cầu")).thenReturn(false);

        var request = new UsageRequests.RecordCustomFee(periodId, roomServiceId, 250000L, null);
        var response = service.recordCustomFee(request);

        assertNotNull(response);
        assertEquals(250000L, response.manualAmount());
        assertNull(response.quantity());

        verify(repo).insertServiceUsage(any(UUID.class), eq(periodId), eq(roomServiceId), isNull(), eq(250000L), eq(accountId), eq(now));
    }

    @Test
    @DisplayName("Luồng 3a: Từ chối khi cùng khoản đã ghi bằng phí phát sinh FEE (HTTP 409 DUPLICATE_FEE_SOURCE)")
    void recordCustomFee_Fails_WhenDuplicateFeeSource() {
        when(repo.lockPeriodForUpdate(periodId)).thenReturn(Optional.of(createLockedPeriod("OPEN")));
        when(repo.getInvoiceLifecycle(periodId)).thenReturn(Optional.empty());
        when(repo.getServiceConfigInfo(roomServiceId)).thenReturn(Optional.of(
            new UsageRepository.ServiceConfigInfo(roomServiceId, roomId, UUID.randomUUID(), "Vệ sinh theo yêu cầu", "CUSTOM", "lần", hostId)
        ));
        when(repo.hasServiceUsage(periodId, roomServiceId)).thenReturn(false);
        when(repo.hasMatchingAdjustmentFee(periodId, "Vệ sinh theo yêu cầu")).thenReturn(true);

        var request = new UsageRequests.RecordCustomFee(periodId, roomServiceId, 250000L, null);
        var ex = assertThrows(UsageFailure.class, () -> service.recordCustomFee(request));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("DUPLICATE_FEE_SOURCE", ex.getCode());
    }

    @Test
    @DisplayName("Luồng 3b: Thêm phí phát sinh không gắn dịch vụ thành công")
    void addFeeAdjustment_Success() {
        when(repo.lockPeriodForUpdate(periodId)).thenReturn(Optional.of(createLockedPeriod("OPEN")));
        when(repo.getInvoiceLifecycle(periodId)).thenReturn(Optional.empty());
        when(repo.hasMatchingAdjustmentFee(periodId, "Phí sửa khóa")).thenReturn(false);

        var request = new UsageRequests.AddFeeAdjustment(periodId, "Phí sửa khóa", 150000L, null);
        var response = service.addFeeAdjustment(request);

        assertNotNull(response);
        assertEquals("FEE", response.type());
        assertEquals("Phí sửa khóa", response.description());
        assertEquals(150000L, response.amount());

        verify(repo).insertPeriodAdjustment(any(UUID.class), eq(periodId), eq("FEE"), eq("Phí sửa khóa"), eq(150000L), eq(accountId), eq(now));
    }

    @Test
    @DisplayName("Luồng 3b: Từ chối khi nội dung điều chỉnh rỗng (HTTP 400 EMPTY_ADJUSTMENT_DESCRIPTION)")
    void addFeeAdjustment_Fails_WhenDescriptionEmpty() {
        var request = new UsageRequests.AddFeeAdjustment(periodId, "   ", 150000L, null);
        var ex = assertThrows(UsageFailure.class, () -> service.addFeeAdjustment(request));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("EMPTY_ADJUSTMENT_DESCRIPTION", ex.getCode());
    }

    @Test
    @DisplayName("Luồng 3c: Thêm khoản giảm trừ thành công với độ lớn không âm")
    void addDiscountAdjustment_Success() {
        when(repo.lockPeriodForUpdate(periodId)).thenReturn(Optional.of(createLockedPeriod("OPEN")));
        when(repo.getInvoiceLifecycle(periodId)).thenReturn(Optional.empty());

        var request = new UsageRequests.AddDiscountAdjustment(periodId, "Giảm giá tiền phòng", 500000L, null);
        var response = service.addDiscountAdjustment(request);

        assertNotNull(response);
        assertEquals("DISCOUNT", response.type());
        assertEquals("Giảm giá tiền phòng", response.description());
        assertEquals(500000L, response.amount());

        verify(repo).insertPeriodAdjustment(any(UUID.class), eq(periodId), eq("DISCOUNT"), eq("Giảm giá tiền phòng"), eq(500000L), eq(accountId), eq(now));
    }

    @Test
    @DisplayName("Luồng 3c: Từ chối khi số tiền giảm trừ là số âm (HTTP 400 INVALID_AMOUNT)")
    void addDiscountAdjustment_Fails_WhenNegativeAmount() {
        var request = new UsageRequests.AddDiscountAdjustment(periodId, "Giảm giá tiền phòng", -500000L, null);
        var ex = assertThrows(UsageFailure.class, () -> service.addDiscountAdjustment(request));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_AMOUNT", ex.getCode());
    }
}
