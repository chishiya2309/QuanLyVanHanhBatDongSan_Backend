package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DepositContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RoomServiceConfigRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DocumentDataExtractor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.VietnameseNumberToWordsConverter;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class ContractDocumentDataExtractor implements DocumentDataExtractor {

    private final RentalContractRepository rentalContractRepository;
    private final DepositContractRepository depositContractRepository;
    private final RoomServiceConfigRepository roomServiceConfigRepository;
    private final FundingRepository fundingRepository;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DecimalFormat CURRENCY_FMT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.GERMAN); // uses dots for thousands
        CURRENCY_FMT = new DecimalFormat("#,##0", symbols);
    }

    @Override
    public boolean supports(TemplateType type) {
        return type == TemplateType.RENTAL_CONTRACT || type == TemplateType.DEPOSIT_CONTRACT;
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentData extract(UUID sourceId, UUID hostId) {
        // Try RentalContract first
        Optional<RentalContract> rentalOpt = rentalContractRepository.findByIdAndHost_Id(sourceId, hostId);
        if (rentalOpt.isPresent()) {
            return extractRentalContract(rentalOpt.get(), hostId);
        }

        // Try DepositContract
        Optional<DepositContract> depositOpt = depositContractRepository.findByIdAndHost_Id(sourceId, hostId);
        if (depositOpt.isPresent()) {
            return extractDepositContract(depositOpt.get(), hostId);
        }

        throw new ResourceNotFoundException(DocumentMessages.DOCUMENT_SOURCE_NOT_FOUND);
    }

    private DocumentData extractRentalContract(RentalContract contract, UUID hostId) {
        Map<String, String> values = new LinkedHashMap<>();
        Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();

        Host host = contract.getHost();
        Customer customer = contract.getCustomer();
        var partySnapshot = contract.getPartySnapshot();

        // 1. Host Info
        populateHostInfo(values, host, hostId);

        // 2. Customer Info
        populateCustomerInfo(values, customer, partySnapshot);

        // 3. Room & Building Info
        RoomTenancy tenancy = contract.getCurrentTenancy();
        Room room = tenancy != null ? tenancy.getRoom() : null;
        populateRoomInfo(values, room);

        // 4. Contract Terms & Financials
        values.put("so_hop_dong", defaultStr(contract.getContractNumber()));
        values.put("ma_hop_dong", defaultStr(contract.getContractNumber()));

        LocalDate today = LocalDate.now();
        values.put("hom_nay", String.valueOf(today.getDayOfMonth()));
        values.put("ngay_hien_tai", String.valueOf(today.getDayOfMonth()));
        values.put("thang_hien_tai", String.valueOf(today.getMonthValue()));
        values.put("nam_hien_tai", String.valueOf(today.getYear()));
        values.put("ngay_nay", String.valueOf(today.getDayOfMonth()));
        values.put("thang_nay", String.valueOf(today.getMonthValue()));
        values.put("thang _nay", String.valueOf(today.getMonthValue()));
        values.put("nam_nay", String.valueOf(today.getYear()));
        values.put("ngay", String.valueOf(today.getDayOfMonth()));
        values.put("thang", String.valueOf(today.getMonthValue()));
        values.put("nam", String.valueOf(today.getYear()));
        values.put("ngay_ky", today.format(DATE_FMT));

        if (contract.getCreatedAt() != null) {
            LocalDate createdDate = LocalDate.ofInstant(contract.getCreatedAt(), ZoneId.systemDefault());
            values.put("ngay_lap_hop_dong", createdDate.format(DATE_FMT));
        } else {
            values.put("ngay_lap_hop_dong", LocalDate.now().format(DATE_FMT));
        }

        LocalDate start = contract.getStartDate();
        LocalDate end = contract.getEndDate();
        values.put("ngay_bat_dau", start != null ? start.format(DATE_FMT) : "---");
        values.put("ngay_ket_thuc", end != null ? end.format(DATE_FMT) : "---");

        if (start != null && end != null) {
            Period p = Period.between(start, end);
            int totalMonths = p.getYears() * 12 + p.getMonths();
            if (totalMonths <= 0) totalMonths = 1;
            values.put("thoi_han_thang", String.valueOf(totalMonths));
        } else {
            values.put("thoi_han_thang", "---");
        }

        BigDecimal rent = tenancy != null && tenancy.getRent() != null ? tenancy.getRent() : BigDecimal.ZERO;
        values.put("gia_thue", CURRENCY_FMT.format(rent));
        values.put("gia_thue_so", CURRENCY_FMT.format(rent));
        values.put("gia_thue_chu", VietnameseNumberToWordsConverter.convert(rent));
        values.put("gia_thue_bang_chu", VietnameseNumberToWordsConverter.convert(rent));

        BigDecimal deposit = contract.getDepositRequired() != null ? contract.getDepositRequired() : BigDecimal.ZERO;
        values.put("tien_coc", CURRENCY_FMT.format(deposit));
        values.put("tien_coc_so", CURRENCY_FMT.format(deposit));
        values.put("tien_coc_chu", VietnameseNumberToWordsConverter.convert(deposit));
        values.put("tien_coc_bang_chu", VietnameseNumberToWordsConverter.convert(deposit));

        values.put("chu_ky_thanh_toan", (contract.getCycleMonths() != null ? contract.getCycleMonths() : 1) + " tháng/lần");
        values.put("ngay_chot_tien_hang_thang", "Ngày " + (contract.getBillingAnchor() != null ? contract.getBillingAnchor() : 1) + " hàng tháng");

        // 5. Room Services Table
        if (room != null) {
            List<Map<String, String>> serviceItems = new ArrayList<>();
            List<RoomServiceConfig> configs = roomServiceConfigRepository.forRoom(room.getId(), hostId);
            int idx = 1;
            for (RoomServiceConfig cfg : configs) {
                CatalogService svc = cfg.getCatalogService();
                if (svc != null) {
                    Map<String, String> row = new LinkedHashMap<>();
                    row.put("stt", String.valueOf(idx++));
                    row.put("ten_dich_vu", defaultStr(svc.getName()));
                    row.put("don_gia", cfg.getDefaultQuantity() != null && cfg.getDefaultQuantity().compareTo(BigDecimal.ZERO) > 0 ? CURRENCY_FMT.format(cfg.getDefaultQuantity()) : "---");
                    row.put("don_vi", defaultStr(svc.getUnit()));
                    row.put("loai_tinh_phi", translateChargeMethod(svc.getMethod()));
                    serviceItems.add(row);
                }
            }
            tables.put("service_items", serviceItems);
        }

        return DocumentData.builder()
                .type(TemplateType.RENTAL_CONTRACT)
                .values(values)
                .tables(tables)
                .build();
    }

    private DocumentData extractDepositContract(DepositContract contract, UUID hostId) {
        Map<String, String> values = new LinkedHashMap<>();
        Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();

        // Deposit exports never fill missing historical fields from live profiles.
        var party = contract.getPartySnapshot();
        populateHostInfo(values, null, hostId);
        populateCustomerInfo(values, null, party);
        if (party != null) {
            values.put("chu_nha_ten", defaultStr(party.hostName()));
            values.put("chu_nha_dia_chi", defaultStr(party.hostAddress()));
            values.put("chu_nha_sdt", defaultStr(party.hostPhone()));
            values.put("chu_nha_email", defaultStr(party.hostEmail()));
            values.put("ten_nhan_vien", defaultStr(party.hostName()));
            values.put("sdt_nv", defaultStr(party.hostPhone()));
            values.put("dia_chi_nv", defaultStr(party.hostAddress()));
            values.put("khach_thue_email", defaultStr(party.customerEmail()));
            values.put("khach_thue_dia_chi", defaultStr(party.customerAddress()));
            values.put("khach_thue_dia_chi_thuong_tru", defaultStr(party.customerAddress()));
            if (party.customerBirthDate() != null) {
                values.put("khach_thue_ngay_sinh", LocalDate.parse(party.customerBirthDate()).format(DATE_FMT));
            }
        }

        // 3. Room & Building Info
        Room room = contract.getRoom();
        populateRoomInfo(values, room);

        // 4. Contract Terms & Financials
        values.put("so_hop_dong", defaultStr(contract.getContractNumber()));
        values.put("ma_hop_dong", defaultStr(contract.getContractNumber()));

        LocalDate today = LocalDate.now();
        values.put("hom_nay", String.valueOf(today.getDayOfMonth()));
        values.put("ngay_hien_tai", String.valueOf(today.getDayOfMonth()));
        values.put("thang_hien_tai", String.valueOf(today.getMonthValue()));
        values.put("nam_hien_tai", String.valueOf(today.getYear()));
        values.put("ngay_nay", String.valueOf(today.getDayOfMonth()));
        values.put("thang_nay", String.valueOf(today.getMonthValue()));
        values.put("thang _nay", String.valueOf(today.getMonthValue()));
        values.put("nam_nay", String.valueOf(today.getYear()));
        values.put("ngay", String.valueOf(today.getDayOfMonth()));
        values.put("thang", String.valueOf(today.getMonthValue()));
        values.put("nam", String.valueOf(today.getYear()));
        values.put("ngay_ky", today.format(DATE_FMT));

        if (contract.getCreatedAt() != null) {
            LocalDate createdDate = LocalDate.ofInstant(contract.getCreatedAt(), ZoneId.systemDefault());
            values.put("ngay_lap_hop_dong", createdDate.format(DATE_FMT));
        } else {
            values.put("ngay_lap_hop_dong", LocalDate.now().format(DATE_FMT));
        }

        LocalDate reservedFrom = contract.getReservedFrom();
        LocalDate moveIn = contract.getMoveInDate();
        values.put("ngay_dat_coc", reservedFrom != null ? reservedFrom.format(DATE_FMT) : "---");
        values.put("ngay_nhan_phong_du_kien", moveIn != null ? moveIn.format(DATE_FMT) : "---");

        BigDecimal deposit = contract.getAmountRequired() != null ? contract.getAmountRequired() : BigDecimal.ZERO;
        values.put("tien_coc", CURRENCY_FMT.format(deposit));
        values.put("tien_coc_so", CURRENCY_FMT.format(deposit));
        values.put("tien_coc_chu", VietnameseNumberToWordsConverter.convert(deposit));
        values.put("tien_coc_bang_chu", VietnameseNumberToWordsConverter.convert(deposit));

        if (room != null && room.getDefaultRent() != null) {
            values.put("gia_thue", CURRENCY_FMT.format(room.getDefaultRent()));
            values.put("gia_thue_so", CURRENCY_FMT.format(room.getDefaultRent()));
            values.put("gia_thue_chu", VietnameseNumberToWordsConverter.convert(room.getDefaultRent()));
            values.put("gia_thue_bang_chu", VietnameseNumberToWordsConverter.convert(room.getDefaultRent()));
        }

        values.put("ghi_chu", defaultStr(contract.getNote()));

        return DocumentData.builder()
                .type(TemplateType.DEPOSIT_CONTRACT)
                .values(values)
                .tables(tables)
                .build();
    }

    private void populateHostInfo(Map<String, String> values, Host host, UUID hostId) {
        if (host != null) {
            values.put("chu_nha_ten", defaultStr(host.getBusinessName()));
            values.put("chu_nha_sdt", defaultStr(host.getBusinessPhone()));
            values.put("chu_nha_email", defaultStr(host.getBusinessEmail()));
            values.put("chu_nha_dia_chi", defaultStr(host.getOfficeAddress()));
            values.put("ten_nhan_vien", defaultStr(host.getBusinessName()));
            values.put("sdt_nv", defaultStr(host.getBusinessPhone()));
            values.put("dia_chi_nv", defaultStr(host.getOfficeAddress()));
        } else {
            values.put("chu_nha_ten", "---");
            values.put("chu_nha_sdt", "---");
            values.put("chu_nha_email", "---");
            values.put("chu_nha_dia_chi", "---");
            values.put("ten_nhan_vien", "---");
            values.put("sdt_nv", "---");
            values.put("dia_chi_nv", "---");
        }

        // Host default Bank info
        try {
            var bankSources = fundingRepository.list(hostId, FundingType.BANK, true);
            if (bankSources != null && !bankSources.isEmpty()) {
                var details = bankSources.get(0).source().getBankDetails();
                if (details != null) {
                    values.put("chu_nha_ngan_hang", defaultStr(details.getBankCode()));
                    values.put("ten_ngan_hang", defaultStr(details.getBankCode()));
                    values.put("chu_nha_stk", defaultStr(details.getAccountNumber()));
                    values.put("chu_nha_chu_tk", defaultStr(details.getAccountHolder()));
                } else {
                    values.put("chu_nha_ngan_hang", "---");
                    values.put("ten_ngan_hang", "---");
                    values.put("chu_nha_stk", "---");
                    values.put("chu_nha_chu_tk", "---");
                }
            } else {
                values.put("chu_nha_ngan_hang", "---");
                values.put("ten_ngan_hang", "---");
                values.put("chu_nha_stk", "---");
                values.put("chu_nha_chu_tk", "---");
            }
        } catch (Exception e) {
            log.warn("Không thể lấy thông tin tài khoản ngân hàng của host: {}", e.getMessage());
            values.put("chu_nha_ngan_hang", "---");
            values.put("ten_ngan_hang", "---");
            values.put("chu_nha_stk", "---");
            values.put("chu_nha_chu_tk", "---");
        }
    }

    private void populateCustomerInfo(Map<String, String> values, Customer customer,
                                      vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ContractParties snapshot) {
        String name = snapshot != null && snapshot.customerName() != null ? snapshot.customerName() : (customer != null ? customer.getFullName() : null);
        String phone = snapshot != null && snapshot.phone() != null ? snapshot.phone() : (customer != null ? customer.getPhone() : null);
        String cccd = snapshot != null && snapshot.identityNo() != null ? snapshot.identityNo() : (customer != null ? customer.getIdentityNo() : null);
        String email = customer != null ? customer.getEmail() : null;
        LocalDate birthDate = customer != null ? customer.getBirthDate() : null;
        String address = customer != null ? customer.getAddress() : null;

        values.put("khach_thue_ten", defaultStr(name));
        values.put("khach_thue_sdt", defaultStr(phone));
        values.put("khach_thue_email", defaultStr(email));
        values.put("khach_thue_cccd", defaultStr(cccd));
        values.put("khach_thue_ngay_sinh", birthDate != null ? birthDate.format(DATE_FMT) : "---");
        values.put("khach_thue_dia_chi_thuong_tru", defaultStr(address));
        values.put("khach_thue_dia_chi", defaultStr(address));
        values.put("khach_thue_cccd_ngay_cap", "---");
        values.put("khach_thue_cccd_noi_cap", "---");
    }

    private void populateRoomInfo(Map<String, String> values, Room room) {
        if (room != null) {
            values.put("ma_phong", defaultStr(room.getCode()));
            values.put("phong_so", defaultStr(room.getCode()));
            values.put("ten_phong", defaultStr(room.getName()));
            values.put("dien_tich", room.getArea() != null ? room.getArea().stripTrailingZeros().toPlainString() + " m²" : "---");

            Floor floor = room.getFloor();
            if (floor != null) {
                values.put("tang", defaultStr(floor.getName()));
                Building building = floor.getBuilding();
                if (building != null) {
                    values.put("ten_toa_nha", defaultStr(building.getName()));
                    values.put("dia_chi_toa_nha", defaultStr(building.getAddress()));
                    values.put("toa_nha_dia_chi", defaultStr(building.getAddress()));
                } else {
                    values.put("ten_toa_nha", "---");
                    values.put("dia_chi_toa_nha", "---");
                    values.put("toa_nha_dia_chi", "---");
                }
            } else {
                values.put("tang", "---");
                values.put("ten_toa_nha", "---");
                values.put("dia_chi_toa_nha", "---");
                values.put("toa_nha_dia_chi", "---");
            }
        } else {
            values.put("ma_phong", "---");
            values.put("phong_so", "---");
            values.put("ten_phong", "---");
            values.put("dien_tich", "---");
            values.put("tang", "---");
            values.put("ten_toa_nha", "---");
            values.put("dia_chi_toa_nha", "---");
            values.put("toa_nha_dia_chi", "---");
        }
    }

    private String translateChargeMethod(ChargeMethod method) {
        if (method == null) return "---";
        return switch (method) {
            case METERED -> "Theo công tơ (chỉ số)";
            case FIXED -> "Cố định theo phòng";
            case QUANTITY -> "Theo số lượng / người";
            case CUSTOM -> "Tùy chỉnh";
        };
    }

    private String defaultStr(String val) {
        return (val != null && !val.trim().isEmpty()) ? val.trim() : "---";
    }
}
