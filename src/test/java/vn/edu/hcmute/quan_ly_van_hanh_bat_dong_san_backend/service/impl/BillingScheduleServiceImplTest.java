package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleActionType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleItemResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BillingScheduleResponses.BillingScheduleStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Floor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomTenancy;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BillingScheduleServiceImpl.ExistingInvoiceInfo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class BillingScheduleServiceImplTest {

    @Mock
    private RentalContractRepository rentalContractRepository;
    @Mock
    private AccountRepository accountRepository;

    private BillingScheduleServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BillingScheduleServiceImpl(rentalContractRepository, accountRepository);
    }

    private RentalContract buildContract(LocalDate start, LocalDate end, int cycleMonths, int anchorDay) {
        Building building = new Building();
        building.setId(UUID.randomUUID());
        building.setName("Tòa A");

        Floor floor = new Floor();
        floor.setId(UUID.randomUUID());
        floor.setBuilding(building);

        Room room = new Room();
        room.setId(UUID.randomUUID());
        room.setName("P.101");
        room.setFloor(floor);

        Customer customer = org.mockito.Mockito.mock(Customer.class);
        org.mockito.Mockito.when(customer.getFullName()).thenReturn("Nguyễn Văn A");

        RentalContract contract = new RentalContract();
        contract.setId(UUID.randomUUID());
        contract.setStartDate(start);
        contract.setEndDate(end);
        contract.setCycleMonths(cycleMonths);
        contract.setBillingAnchor(anchorDay);
        contract.setStatus(RentalStatus.ACTIVE);
        contract.setCustomer(customer);

        RoomTenancy tenancy = RoomTenancy.builder()
                .id(UUID.randomUUID())
                .rentalContract(contract)
                .room(room)
                .fromDate(start)
                .toDate(end)
                .rent(BigDecimal.valueOf(3000000))
                .build();
        contract.setTenancies(List.of(tenancy));
        return contract;
    }

    @Test
    void shouldClampAnchorDay31ToEndOfMonthWithoutMutatingOriginalAnchor() {
        // 2024 is leap year -> Feb has 29 days
        RentalContract contract = buildContract(LocalDate.of(2024, 1, 31), LocalDate.of(2025, 1, 31), 1, 31);
        BillingScheduleItemResponse item = service.calculateScheduleItem(
                contract, null, null, LocalDate.of(2024, 2, 25));

        assertTrue(item.dataValid());
        assertEquals(LocalDate.of(2024, 1, 31), item.cycleStart());
        assertEquals(LocalDate.of(2024, 2, 29), item.cycleEnd());
        assertEquals(31, item.anchorDay());
        assertEquals(31, contract.getBillingAnchor());
        assertEquals(BillingScheduleStatus.SAP_DEN_KY, item.status());
    }

    @Test
    void shouldHandleYearTransitionAndShortMonth() {
        RentalContract contract = buildContract(LocalDate.of(2025, 12, 31), LocalDate.of(2026, 12, 31), 1, 31);
        BillingScheduleItemResponse item = service.calculateScheduleItem(
                contract, null, null, LocalDate.of(2026, 2, 5));

        assertEquals(LocalDate.of(2025, 12, 31), item.cycleStart());
        assertEquals(LocalDate.of(2026, 1, 31), item.cycleEnd());
        assertEquals(BillingScheduleStatus.QUA_HAN, item.status());
        assertEquals(5L, item.overdueDays());
    }

    @Test
    void shouldLimitCycleEndToContractEndDate() {
        RentalContract contract = buildContract(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 20), 1, 1);
        BillingScheduleItemResponse item = service.calculateScheduleItem(
                contract, null, null, LocalDate.of(2026, 1, 20));

        assertEquals(LocalDate.of(2026, 1, 20), item.cycleEnd());
        assertEquals(BillingScheduleStatus.DEN_KY, item.status());
    }

    @Test
    void shouldSplitCycleSegmentsOnMidCycleRoomTransfer() {
        RentalContract contract = buildContract(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 12, 31), 1, 1);
        Room room1 = contract.getTenancies().get(0).getRoom();
        Room room2 = new Room();
        room2.setId(UUID.randomUUID());
        room2.setName("P.102");
        room2.setFloor(room1.getFloor());

        RoomTenancy t1 = RoomTenancy.builder()
                .id(UUID.randomUUID()).rentalContract(contract).room(room1)
                .fromDate(LocalDate.of(2026, 3, 1)).toDate(LocalDate.of(2026, 3, 15))
                .rent(BigDecimal.valueOf(3000000)).build();
        RoomTenancy t2 = RoomTenancy.builder()
                .id(UUID.randomUUID()).rentalContract(contract).room(room2)
                .fromDate(LocalDate.of(2026, 3, 16)).toDate(LocalDate.of(2026, 12, 31))
                .rent(BigDecimal.valueOf(3500000)).build();
        contract.setTenancies(List.of(t1, t2));

        BillingScheduleItemResponse item = service.calculateScheduleItem(
                contract, null, null, LocalDate.of(2026, 4, 1));

        assertTrue(item.hasRoomTransferInCycle());
        assertEquals(2, item.cycleSegments().size());
        assertEquals(15L, item.cycleSegments().get(0).actualDays());
        assertEquals(17L, item.cycleSegments().get(1).actualDays());
        assertEquals(1, item.anchorDay());
    }

    @Test
    void shouldFlagInvalidContractDataWithoutCrashing() {
        RentalContract contract = buildContract(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 0, 1);
        BillingScheduleItemResponse item = service.calculateScheduleItem(
                contract, null, null, LocalDate.of(2026, 2, 1));

        assertFalse(item.dataValid());
        assertNotNull(item.warningMessage());
        assertEquals(BillingScheduleActionType.DISABLED, item.actionType());
    }

    @Test
    void shouldClassifyDraftAndIssuedStatuses() {
        RentalContract contract = buildContract(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 1, 1);
        UUID invoiceId = UUID.randomUUID();

        BillingScheduleItemResponse draftItem = service.calculateScheduleItem(
                contract, null, new ExistingInvoiceInfo(invoiceId, false), LocalDate.of(2026, 2, 1));
        assertEquals(BillingScheduleStatus.DA_CO_BAN_NHAP, draftItem.status());
        assertEquals(BillingScheduleActionType.OPEN_DRAFT, draftItem.actionType());

        BillingScheduleItemResponse issuedItem = service.calculateScheduleItem(
                contract, null, new ExistingInvoiceInfo(invoiceId, true), LocalDate.of(2026, 2, 1));
        assertEquals(BillingScheduleStatus.DA_PHAT_HANH, issuedItem.status());
        assertEquals(BillingScheduleActionType.VIEW_INVOICE, issuedItem.actionType());
    }

    @Test
    void shouldProcess500ContractsUnder1000Ms() {
        RentalContract sample = buildContract(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 1, 15);
        long startNs = System.nanoTime();
        for (int i = 0; i < 500; i++) {
            service.calculateScheduleItem(sample, null, null, LocalDate.of(2026, 2, 10));
        }
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;
        assertTrue(elapsedMs < 1000, "Expected < 1000ms for 500 contracts, actual: " + elapsedMs + "ms");
    }
}
