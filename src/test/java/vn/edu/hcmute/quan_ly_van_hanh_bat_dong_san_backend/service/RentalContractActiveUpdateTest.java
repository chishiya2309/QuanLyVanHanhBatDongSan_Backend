package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RentalContractMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateActiveRentalContractRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.RentalContractServiceImpl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RentalContractActiveUpdateTest {

    @Mock private RentalContractRepository rentalContractRepository;
    @Mock private DepositContractRepository depositContractRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private RoomRepository roomRepository;
    @Mock private HostRepository hostRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private RoomStateSyncService roomStateSyncService;
    @Mock private TerminationRecordRepository terminationRecordRepository;
    @Mock private CashLedgerService cashLedgerService;

    @InjectMocks
    private RentalContractServiceImpl service;

    private UUID hostId;
    private UUID contractId;
    private RentalContract activeContract;

    @BeforeEach
    void setUp() {
        hostId = UUID.randomUUID();
        contractId = UUID.randomUUID();
        var principal = new Principal(UUID.randomUUID(), AccountRole.HOST, hostId, null);
        var identity = new SessionIdentity(UUID.randomUUID(), principal, "host");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(identity, null, List.of())
        );

        activeContract = new RentalContract();
        activeContract.setId(contractId);
        activeContract.setContractNumber("HDT-ACT-01");
        activeContract.setStatus(RentalStatus.ACTIVE);
        activeContract.setStartDate(LocalDate.of(2026, 12, 1));
        activeContract.setEndDate(LocalDate.of(2027, 12, 1));
        activeContract.setDepositRequired(new BigDecimal("4500000"));
        activeContract.setCycleMonths(1);
        activeContract.setBillingAnchor(5);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uc27Alt003_updatesNoteAndContactInfoEvenWhenBillingCycleIsLocked() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                .thenReturn(Optional.of(activeContract));
        when(rentalContractRepository.hasCurrentOrFutureInvoice(eq(contractId), any(LocalDate.class)))
                .thenReturn(true);
        when(rentalContractRepository.save(any(RentalContract.class))).thenAnswer(inv -> inv.getArgument(0));

        var req = UpdateActiveRentalContractRequest.builder()
                .note("Bổ sung đăng ký tạm trú và thẻ từ thang máy số 02")
                .contactInfo("SĐT khẩn cấp người thân: 0909111222")
                .cycleMonths(1)
                .billingAnchor(5)
                .build();

        var res = service.updateActiveRentalContract(contractId, req);

        assertEquals("Bổ sung đăng ký tạm trú và thẻ từ thang máy số 02", res.getNote());
        assertEquals("SĐT khẩn cấp người thân: 0909111222", res.getContactInfo());
        assertEquals(Boolean.TRUE, res.getBillingCycleLocked());
        assertEquals(RentalContractMessages.BILLING_CYCLE_LOCKED_BY_INVOICE, res.getBillingCycleLockReason());
        assertEquals(LocalDate.of(2026, 12, 1), res.getStartDate());
    }

    @Test
    void uc27Alt004_allowsChangingBillingCycleWhenNoCurrentOrFutureInvoiceExists() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                .thenReturn(Optional.of(activeContract));
        when(rentalContractRepository.hasCurrentOrFutureInvoice(eq(contractId), any(LocalDate.class)))
                .thenReturn(false);
        when(rentalContractRepository.save(any(RentalContract.class))).thenAnswer(inv -> inv.getArgument(0));

        var req = UpdateActiveRentalContractRequest.builder()
                .cycleMonths(3)
                .billingAnchor(10)
                .build();

        var res = service.updateActiveRentalContract(contractId, req);

        assertEquals(3, res.getCycleMonths());
        assertEquals(10, res.getBillingAnchor());
        assertEquals(Boolean.FALSE, res.getBillingCycleLocked());
    }

    @Test
    void uc27Alt005_rejectsChangingBillingCycleOrAnchorWhenCurrentOrFutureInvoiceExists() {
        when(rentalContractRepository.findByIdAndHost_IdForUpdate(contractId, hostId))
                .thenReturn(Optional.of(activeContract));
        when(rentalContractRepository.hasCurrentOrFutureInvoice(eq(contractId), any(LocalDate.class)))
                .thenReturn(true);

        var req = UpdateActiveRentalContractRequest.builder()
                .cycleMonths(6)
                .build();

        ConflictException ex = assertThrows(
                ConflictException.class,
                () -> service.updateActiveRentalContract(contractId, req)
        );
        assertEquals(RentalContractMessages.BILLING_CYCLE_LOCKED_BY_INVOICE, ex.getMessage());
        verify(rentalContractRepository, never()).save(any());
    }

    @Test
    void uc27Val005_rejectsBillingCycleExceedingSixtyMonths() {
        var req = UpdateActiveRentalContractRequest.builder()
                .cycleMonths(99999)
                .build();

        BadRequestException ex = assertThrows(
                BadRequestException.class,
                () -> service.updateActiveRentalContract(contractId, req)
        );
        assertEquals(RentalContractMessages.CYCLE_MONTHS_INVALID, ex.getMessage());
        verify(rentalContractRepository, never()).save(any());
    }

    @Test
    void uc27Val006_rejectsDepositExceedingMaxLimit() {
        var req = UpdateActiveRentalContractRequest.builder()
                .depositRequired(new BigDecimal("999999999999999999"))
                .build();

        BadRequestException ex = assertThrows(
                BadRequestException.class,
                () -> service.updateActiveRentalContract(contractId, req)
        );
        assertEquals(RentalContractMessages.DEPOSIT_MAX_EXCEEDED, ex.getMessage());
        verify(rentalContractRepository, never()).save(any());
    }
}
