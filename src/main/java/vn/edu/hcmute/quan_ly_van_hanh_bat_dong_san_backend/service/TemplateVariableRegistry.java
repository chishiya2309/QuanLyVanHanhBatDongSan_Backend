package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateVariable;

import java.util.*;
import java.util.stream.Collectors;

@Component
public class TemplateVariableRegistry {

    private final Map<TemplateType, List<TemplateVariable>> registry = new EnumMap<>(TemplateType.class);

    public TemplateVariableRegistry() {
        initDepositContractVariables();
        initRentalContractVariables();
        initHandoverVariables();
        initInvoiceVariables();
        initReceiptVariables();
        initDisbursementVariables();
    }

    public List<TemplateVariable> getSupportedVariables(TemplateType type) {
        return registry.getOrDefault(type, Collections.emptyList());
    }

    public Set<String> getSupportedVariableKeys(TemplateType type) {
        return getSupportedVariables(type).stream()
                .map(TemplateVariable::getKey)
                .collect(Collectors.toSet());
    }

    public Set<String> getRequiredVariableKeys(TemplateType type) {
        return Collections.emptySet();
    }

    private void initDepositContractVariables() {
        List<TemplateVariable> vars = new ArrayList<>();
        addHostVariables(vars, TemplateType.DEPOSIT_CONTRACT);
        addCustomerVariables(vars, TemplateType.DEPOSIT_CONTRACT);
        addRoomVariables(vars, TemplateType.DEPOSIT_CONTRACT);

        vars.add(var("{ma_hop_dong}", "Mã hợp đồng đặt cọc", TemplateType.DEPOSIT_CONTRACT, true, "HDC-20261110-1234"));
        vars.add(var("{ngay_ky}", "Ngày ký thỏa thuận cọc", TemplateType.DEPOSIT_CONTRACT, false, "10/11/2026"));
        vars.add(var("{tien_coc}", "Số tiền đặt cọc (VNĐ)", TemplateType.DEPOSIT_CONTRACT, true, "4,500,000"));
        vars.add(var("{tien_coc_bang_chu}", "Số tiền cọc bằng chữ", TemplateType.DEPOSIT_CONTRACT, false, "Bốn triệu năm trăm nghìn đồng"));
        vars.add(var("{gia_thue}", "Giá thuê thỏa thuận (VNĐ)", TemplateType.DEPOSIT_CONTRACT, false, "4,500,000"));
        vars.add(var("{ngay_bat_dau}", "Ngày dự kiến bắt đầu thuê / dọn vào", TemplateType.DEPOSIT_CONTRACT, false, "15/11/2026"));
        vars.add(var("{thoi_han_thang}", "Thời hạn thuê dự kiến (tháng)", TemplateType.DEPOSIT_CONTRACT, false, "12"));

        registry.put(TemplateType.DEPOSIT_CONTRACT, vars);
    }

    private void initRentalContractVariables() {
        List<TemplateVariable> vars = new ArrayList<>();
        addHostVariables(vars, TemplateType.RENTAL_CONTRACT);
        addCustomerVariables(vars, TemplateType.RENTAL_CONTRACT);
        addRoomVariables(vars, TemplateType.RENTAL_CONTRACT);

        vars.add(var("{ma_hop_dong}", "Mã hợp đồng thuê", TemplateType.RENTAL_CONTRACT, true, "HDT-20261112-9039"));
        vars.add(var("{ngay_ky}", "Ngày lập / ký kết hợp đồng", TemplateType.RENTAL_CONTRACT, false, "12/11/2026"));
        vars.add(var("{ngay_bat_dau}", "Ngày bắt đầu tính tiền thuê", TemplateType.RENTAL_CONTRACT, true, "15/11/2026"));
        vars.add(var("{ngay_ket_thuc}", "Ngày hết hạn hợp đồng thuê", TemplateType.RENTAL_CONTRACT, true, "15/11/2027"));
        vars.add(var("{thoi_han_thang}", "Thời hạn thuê tính theo tháng", TemplateType.RENTAL_CONTRACT, false, "12"));
        vars.add(var("{gia_thue}", "Giá thuê phòng hàng tháng (VNĐ)", TemplateType.RENTAL_CONTRACT, true, "4,500,000"));
        vars.add(var("{gia_thue_bang_chu}", "Giá thuê viết bằng chữ", TemplateType.RENTAL_CONTRACT, false, "Bốn triệu năm trăm nghìn đồng"));
        vars.add(var("{tien_coc}", "Số tiền cam kết cọc (VNĐ)", TemplateType.RENTAL_CONTRACT, true, "4,500,000"));
        vars.add(var("{tien_coc_bang_chu}", "Số tiền cọc viết bằng chữ", TemplateType.RENTAL_CONTRACT, false, "Bốn triệu năm trăm nghìn đồng"));
        vars.add(var("{chu_ky_thanh_toan}", "Chu kỳ thanh toán", TemplateType.RENTAL_CONTRACT, false, "1 tháng"));
        vars.add(var("{ngay_chot_tien_phong}", "Ngày chốt công nợ hàng tháng", TemplateType.RENTAL_CONTRACT, false, "Ngày 1 hàng tháng"));
        vars.add(var("{dieu_khoan_dich_vu}", "Bảng kê đơn giá dịch vụ áp dụng", TemplateType.RENTAL_CONTRACT, false, "Điện: 3.500đ/kWh, Nước: 20.000đ/m3"));

        registry.put(TemplateType.RENTAL_CONTRACT, vars);
    }

    private void initHandoverVariables() {
        List<TemplateVariable> vars = new ArrayList<>();
        addHostVariables(vars, TemplateType.HANDOVER);
        addCustomerVariables(vars, TemplateType.HANDOVER);
        addRoomVariables(vars, TemplateType.HANDOVER);

        vars.add(var("{ma_bien_ban}", "Mã biên bản bàn giao", TemplateType.HANDOVER, true, "BBBG-20261116-001"));
        vars.add(var("{loai_ban_giao}", "Loại bàn giao (NHẬN PHÒNG / TRẢ PHÒNG)", TemplateType.HANDOVER, true, "NHẬN PHÒNG"));
        vars.add(var("{thoi_diem_ban_giao}", "Thời điểm thực hiện bàn giao", TemplateType.HANDOVER, true, "16/11/2026 18:00"));
        vars.add(var("{hien_trang_phong}", "Nhận xét hiện trạng tổng quan của phòng", TemplateType.HANDOVER, true, "Phòng sạch sẽ, tường mới sơn"));
        vars.add(var("{chi_so_dien_ban_dau}", "Chỉ số điện lúc nhận phòng", TemplateType.HANDOVER, false, "123"));
        vars.add(var("{chi_so_nuoc_ban_dau}", "Chỉ số nước lúc nhận phòng", TemplateType.HANDOVER, false, "45"));
        vars.add(var("{chi_so_dien_chot_tra}", "Chỉ số điện chốt trả phòng", TemplateType.HANDOVER, false, "250"));
        vars.add(var("{chi_so_nuoc_chot_tra}", "Chỉ số nước chốt trả phòng", TemplateType.HANDOVER, false, "60"));
        vars.add(var("{danh_sach_tai_san}", "Bảng kê hiện trạng tài sản bàn giao", TemplateType.HANDOVER, false, "Máy lạnh: Tốt, Tủ lạnh: Tốt"));

        registry.put(TemplateType.HANDOVER, vars);
    }

    private void initInvoiceVariables() {
        List<TemplateVariable> vars = new ArrayList<>();
        addHostVariables(vars, TemplateType.INVOICE);
        addCustomerVariables(vars, TemplateType.INVOICE);
        addRoomVariables(vars, TemplateType.INVOICE);

        vars.add(var("{ma_hoa_don}", "Mã số hóa đơn", TemplateType.INVOICE, true, "HD-202611-001"));
        vars.add(var("{ngay_lap}", "Ngày lập hóa đơn", TemplateType.INVOICE, true, "01/11/2026"));
        vars.add(var("{ky_thanh_toan}", "Kỳ hóa đơn thanh toán", TemplateType.INVOICE, true, "Tháng 11/2026"));
        vars.add(var("{han_thanh_toan}", "Hạn thanh toán", TemplateType.INVOICE, false, "10/11/2026"));
        vars.add(var("{tong_tien}", "Tổng số tiền cần thanh toán (VNĐ)", TemplateType.INVOICE, true, "5,250,000"));
        vars.add(var("{tong_tien_bang_chu}", "Tổng số tiền viết bằng chữ", TemplateType.INVOICE, false, "Năm triệu hai trăm năm mươi nghìn đồng"));
        vars.add(var("{da_thanh_toan}", "Số tiền đã thanh toán (VNĐ)", TemplateType.INVOICE, false, "1,000,000"));
        vars.add(var("{con_no}", "Số tiền còn nợ (VNĐ)", TemplateType.INVOICE, false, "4,250,000"));
        vars.add(var("{trang_thai_thanh_toan}", "Trạng thái thanh toán", TemplateType.INVOICE, false, "Thanh toán một phần"));
        vars.add(var("{ma_thanh_toan}", "Mã nhận diện thanh toán", TemplateType.INVOICE, false, "INV202611001"));
        vars.add(var("{ngan_hang_thu_huong}", "Ngân hàng thụ hưởng", TemplateType.INVOICE, false, "MB Bank"));
        vars.add(var("{so_tai_khoan}", "Số tài khoản thụ hưởng", TemplateType.INVOICE, false, "0123456789"));
        vars.add(var("{chu_tai_khoan}", "Chủ tài khoản thụ hưởng", TemplateType.INVOICE, false, "NGUYEN VAN CHU"));
        vars.add(var("{noi_dung_thanh_toan}", "Diễn giải chi tiết / Nội dung chuyển khoản", TemplateType.INVOICE, false, "INV202611001"));
        vars.add(var("{qr_thanh_toan}", "Hình ảnh mã QR VietQR động", TemplateType.INVOICE, false, "[QR VietQR]"));
        vars.add(var("{ten_khoan_phi}", "Tên khoản phí (cột bảng lặp)", TemplateType.INVOICE, false, "Tiền điện"));
        vars.add(var("{dien_giai_phi}", "Diễn giải / chỉ số (cột bảng lặp)", TemplateType.INVOICE, false, "100 -> 150 (50 kWh)"));
        vars.add(var("{so_luong}", "Số lượng (cột bảng lặp)", TemplateType.INVOICE, false, "50"));
        vars.add(var("{don_gia}", "Đơn giá (cột bảng lặp)", TemplateType.INVOICE, false, "3,500"));
        vars.add(var("{thanh_tien}", "Thành tiền (cột bảng lặp)", TemplateType.INVOICE, false, "175,000"));

        registry.put(TemplateType.INVOICE, vars);
    }

    private void initReceiptVariables() {
        List<TemplateVariable> vars = new ArrayList<>();
        addHostVariables(vars, TemplateType.RECEIPT);
        addCustomerVariables(vars, TemplateType.RECEIPT);
        addRoomVariables(vars, TemplateType.RECEIPT);

        vars.add(var("{ma_phieu}", "Mã phiếu thu", TemplateType.RECEIPT, true, "PT-202611-001"));
        vars.add(var("{ngay_lap}", "Ngày thu tiền", TemplateType.RECEIPT, true, "02/11/2026"));
        vars.add(var("{tong_tien}", "Số tiền đã thu (VNĐ)", TemplateType.RECEIPT, true, "5,250,000"));
        vars.add(var("{tong_tien_bang_chu}", "Số tiền thu viết bằng chữ", TemplateType.RECEIPT, false, "Năm triệu hai trăm năm mươi nghìn đồng"));
        vars.add(var("{noi_dung_thanh_toan}", "Lý do nộp tiền", TemplateType.RECEIPT, false, "Thanh toán tiền phòng tháng 11/2026"));
        vars.add(var("{phuong_thuc_thanh_toan}", "Phương thức thanh toán", TemplateType.RECEIPT, false, "Chuyển khoản ngân hàng"));

        registry.put(TemplateType.RECEIPT, vars);
    }

    private void initDisbursementVariables() {
        List<TemplateVariable> vars = new ArrayList<>();
        addHostVariables(vars, TemplateType.DISBURSEMENT);
        addCustomerVariables(vars, TemplateType.DISBURSEMENT);
        addRoomVariables(vars, TemplateType.DISBURSEMENT);

        vars.add(var("{ma_phieu}", "Mã phiếu chi / hoàn cọc", TemplateType.DISBURSEMENT, true, "PC-202611-001"));
        vars.add(var("{ngay_lap}", "Ngày chi tiền", TemplateType.DISBURSEMENT, true, "16/11/2026"));
        vars.add(var("{tong_tien}", "Số tiền chi (VNĐ)", TemplateType.DISBURSEMENT, true, "4,500,000"));
        vars.add(var("{tong_tien_bang_chu}", "Số tiền chi viết bằng chữ", TemplateType.DISBURSEMENT, false, "Bốn triệu năm trăm nghìn đồng"));
        vars.add(var("{noi_dung_thanh_toan}", "Lý do chi tiền", TemplateType.DISBURSEMENT, false, "Hoàn trả tiền đặt cọc thanh lý hợp đồng"));
        vars.add(var("{phuong_thuc_thanh_toan}", "Phương thức chi tiền", TemplateType.DISBURSEMENT, false, "Chuyển khoản"));

        registry.put(TemplateType.DISBURSEMENT, vars);
    }

    private void addHostVariables(List<TemplateVariable> vars, TemplateType type) {
        vars.add(var("{chu_nha_ten}", "Họ và tên chủ nhà / Đại diện", type, true, "Nguyễn Văn A"));
        vars.add(var("{chu_nha_sdt}", "Số điện thoại chủ nhà", type, false, "0912345678"));
        vars.add(var("{chu_nha_email}", "Email chủ nhà", type, false, "chunha@example.com"));
        vars.add(var("{chu_nha_cccd}", "Số CCCD/CMND chủ nhà", type, false, "079090123456"));
        vars.add(var("{chu_nha_cccd_ngay_cap}", "Ngày cấp CCCD chủ nhà", type, false, "01/01/2021"));
        vars.add(var("{chu_nha_dia_chi}", "Địa chỉ liên hệ chủ nhà", type, false, "123 Đường Số 1, TP. Thủ Đức"));
        vars.add(var("{chu_nha_ngan_hang}", "Tên ngân hàng thụ hưởng", type, false, "Vietcombank"));
        vars.add(var("{chu_nha_stk}", "Số tài khoản ngân hàng", type, false, "1012345678"));
        vars.add(var("{chu_nha_chu_tk}", "Tên chủ tài khoản ngân hàng", type, false, "NGUYEN VAN A"));
    }

    private void addCustomerVariables(List<TemplateVariable> vars, TemplateType type) {
        vars.add(var("{khach_thue_ten}", "Họ và tên khách thuê", type, true, "Trần Văn B"));
        vars.add(var("{khach_thue_sdt}", "Số điện thoại khách thuê", type, false, "0987654321"));
        vars.add(var("{khach_thue_email}", "Email khách thuê", type, false, "khach@example.com"));
        vars.add(var("{khach_thue_cccd}", "Số CCCD/CMND khách thuê", type, false, "079201987654"));
        vars.add(var("{khach_thue_cccd_ngay_cap}", "Ngày cấp CCCD khách thuê", type, false, "15/05/2022"));
        vars.add(var("{khach_thue_cccd_noi_cap}", "Nơi cấp CCCD khách thuê", type, false, "Cục CSQLHC về TTXH"));
        vars.add(var("{khach_thue_dia_chi}", "Địa chỉ liên hệ/thường trú khách thuê", type, false, "456 Đường ABC, Phường 1, Quận 3"));
    }

    private void addRoomVariables(List<TemplateVariable> vars, TemplateType type) {
        vars.add(var("{phong_so}", "Số phòng / Tên phòng", type, true, "p04"));
        vars.add(var("{tang}", "Tầng của phòng", type, false, "Tầng 2"));
        vars.add(var("{dien_tich}", "Diện tích phòng (m2)", type, false, "25 m2"));
        vars.add(var("{toa_nha_ten}", "Tên tòa nhà", type, false, "Tòa nhà Sunshine"));
        vars.add(var("{toa_nha_dia_chi}", "Địa chỉ tòa nhà", type, false, "Số 10 Đường Võ Văn Ngân, TP. Thủ Đức"));
    }

    private TemplateVariable var(String key, String description, TemplateType type, boolean required, String sample) {
        return TemplateVariable.builder()
                .key(key)
                .description(description)
                .type(type)
                .required(false)
                .sampleValue(sample)
                .build();
    }
}
