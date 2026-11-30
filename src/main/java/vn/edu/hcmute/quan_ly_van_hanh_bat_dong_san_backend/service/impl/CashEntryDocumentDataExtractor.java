package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentData;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.VietnameseNumberToWordsConverter;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class CashEntryDocumentDataExtractor {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String EMPTY_FALLBACK = "—";
    private static final String CORE_DATA_ERROR =
            "Tệp mẫu biểu bị lỗi cấu trúc, không thể xuất tài liệu. Vui lòng kiểm tra hoặc cập nhật lại mẫu biểu";

    private static final DecimalFormat CURRENCY_FMT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.GERMAN);
        CURRENCY_FMT = new DecimalFormat("#,##0", symbols);
    }

    private final EntityManager entityManager;
    private final CashEntryJpaRepository cashEntryRepository;
    private final HostRepository hostRepository;

    public DocumentData extract(CashEntry entry, TemplateType templateType) {
        validateCoreFields(entry);

        UUID hostId = entry.getHostId();
        Host host = hostRepository.findById(hostId).orElse(null);

        var occurredVn = entry.getOccurredAt().atZone(VN_ZONE);
        String voucherCode = buildVoucherCode(entry, templateType);
        String amountFormatted = CURRENCY_FMT.format(entry.getAmount()) + " VND";
        String amountWords = VietnameseNumberToWordsConverter.convert(entry.getAmount());
        String categoryName = resolveCategoryName(entry.getCategoryCode());
        String sourceName = entry.getSource() != null ? nonBlankOrFallback(entry.getSource().getName()) : EMPTY_FALLBACK;
        String paymentMethod = formatPaymentMethod(entry.getMethod());

        String areaName = resolveSingleString("SELECT name FROM areas WHERE id = :id AND host_id = :hostId", entry.getAreaId(), hostId);
        String buildingName = resolveSingleString("SELECT name FROM buildings WHERE id = :id", entry.getBuildingId(), null);
        String roomName = resolveSingleString("SELECT code FROM rooms WHERE id = :id", entry.getRoomId(), null);
        String propertyScope = buildPropertyScopeLabel(areaName, buildingName, roomName);

        boolean isTransfer = entry.getTransferId() != null || "INTERNAL_TRANSFER".equalsIgnoreCase(entry.getOrigin());
        TransferInfo transferInfo = isTransfer ? resolveTransferInfo(hostId, entry) : null;

        String counterpartyName = isTransfer
                ? "Điều chuyển quỹ nội bộ"
                : resolveCounterpartyName(entry);

        String noteText = buildNoteText(entry, transferInfo);

        Map<String, String> values = new LinkedHashMap<>();
        values.put("voucherType", templateType == TemplateType.RECEIPT ? "PHIẾU THU" : "PHIẾU CHI");
        values.put("voucherCode", voucherCode);
        values.put("occurredDate", DATE_FMT.format(occurredVn));
        values.put("occurredDateTime", DATE_TIME_FMT.format(occurredVn));
        values.put("amountNumber", amountFormatted);
        values.put("amountWords", amountWords);
        values.put("categoryName", categoryName);
        values.put("note", noteText);
        values.put("fundingSourceName", sourceName);
        values.put("paymentMethod", paymentMethod);
        values.put("areaName", nonBlankOrFallback(areaName));
        values.put("buildingName", nonBlankOrFallback(buildingName));
        values.put("roomName", nonBlankOrFallback(roomName));
        values.put("propertyScopeLabel", propertyScope);
        values.put("counterpartyName", nonBlankOrFallback(counterpartyName));
        values.put("transferNote", transferInfo != null ? transferInfo.summary() : EMPTY_FALLBACK);
        values.put("fromSourceName", transferInfo != null ? transferInfo.fromSource() : EMPTY_FALLBACK);
        values.put("toSourceName", transferInfo != null ? transferInfo.toSource() : EMPTY_FALLBACK);
        values.put("hostName", host != null ? nonBlankOrFallback(host.getBusinessName()) : EMPTY_FALLBACK);
        values.put("hostPhone", host != null ? nonBlankOrFallback(host.getBusinessPhone()) : EMPTY_FALLBACK);
        values.put("hostAddress", host != null ? nonBlankOrFallback(host.getOfficeAddress()) : EMPTY_FALLBACK);
        values.put("hostEmail", host != null ? nonBlankOrFallback(host.getBusinessEmail()) : EMPTY_FALLBACK);

        return DocumentData.builder()
                .type(templateType)
                .values(values)
                .build();
    }

    private void validateCoreFields(CashEntry entry) {
        if (entry == null || entry.getAmount() <= 0 || entry.getOccurredAt() == null) {
            throw new BadRequestException(CORE_DATA_ERROR);
        }
        String dir = entry.getDirection();
        if (!"IN".equalsIgnoreCase(dir) && !"OUT".equalsIgnoreCase(dir)) {
            throw new BadRequestException(CORE_DATA_ERROR);
        }
    }

    private String buildVoucherCode(CashEntry entry, TemplateType type) {
        String prefix = type == TemplateType.RECEIPT ? "PT" : "PC";
        String shortId = entry.getId().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        return prefix + "-" + shortId;
    }

    private String resolveCategoryName(String categoryCode) {
        if (categoryCode == null || categoryCode.isBlank()) {
            return EMPTY_FALLBACK;
        }
        List<?> rows = entityManager.createNativeQuery("SELECT name FROM cash_categories WHERE code = :code")
                .setParameter("code", categoryCode)
                .setMaxResults(1)
                .getResultList();
        if (!rows.isEmpty() && rows.getFirst() != null) {
            return rows.getFirst().toString();
        }
        return categoryCode;
    }

    private String resolveSingleString(String sql, UUID id, UUID hostId) {
        if (id == null) {
            return null;
        }
        var query = entityManager.createNativeQuery(sql).setParameter("id", id);
        if (hostId != null) {
            query.setParameter("hostId", hostId);
        }
        List<?> rows = query.setMaxResults(1).getResultList();
        return rows.isEmpty() || rows.getFirst() == null ? null : rows.getFirst().toString();
    }

    private String buildPropertyScopeLabel(String areaName, String buildingName, String roomName) {
        if (roomName != null && !roomName.isBlank()) {
            String buildingPart = buildingName != null && !buildingName.isBlank() ? buildingName + " - " : "";
            return buildingPart + "Phòng " + roomName;
        }
        if (buildingName != null && !buildingName.isBlank()) {
            return "Toàn tòa nhà (" + buildingName + ")";
        }
        if (areaName != null && !areaName.isBlank()) {
            return "Chi phí chung (" + areaName + ")";
        }
        return "Chi phí chung";
    }

    private TransferInfo resolveTransferInfo(UUID hostId, CashEntry current) {
        String fromSource = EMPTY_FALLBACK;
        String toSource = EMPTY_FALLBACK;

        if (current.getTransferId() != null) {
            List<CashEntry> pair = cashEntryRepository.findByHostIdAndTransferIdOrderByDirectionAsc(hostId, current.getTransferId());
            for (CashEntry item : pair) {
                String srcName = item.getSource() != null ? nonBlankOrFallback(item.getSource().getName()) : EMPTY_FALLBACK;
                if ("OUT".equalsIgnoreCase(item.getDirection())) {
                    fromSource = srcName;
                } else if ("IN".equalsIgnoreCase(item.getDirection())) {
                    toSource = srcName;
                }
            }
        } else if (current.getSource() != null) {
            if ("OUT".equalsIgnoreCase(current.getDirection())) {
                fromSource = nonBlankOrFallback(current.getSource().getName());
            } else {
                toSource = nonBlankOrFallback(current.getSource().getName());
            }
        }

        String summary = "Giao dịch điều chuyển quỹ nội bộ: Từ [" + fromSource + "] đến [" + toSource + "]";
        return new TransferInfo(fromSource, toSource, summary);
    }

    private String resolveCounterpartyName(CashEntry entry) {
        if (entry.getPayment() != null && entry.getPayment().getId() != null) {
            List<?> rows = entityManager.createNativeQuery("""
                    SELECT c.full_name
                    FROM payments p
                    JOIN invoices i ON i.id = p.invoice_id
                    JOIN customers c ON c.id = i.customer_id
                    WHERE p.id = :paymentId
                    """)
                    .setParameter("paymentId", entry.getPayment().getId())
                    .setMaxResults(1)
                    .getResultList();
            if (!rows.isEmpty() && rows.getFirst() != null) {
                return rows.getFirst().toString();
            }
        }
        if (entry.getDepositId() != null) {
            List<?> rows = entityManager.createNativeQuery("""
                    SELECT c.full_name
                    FROM deposit_contracts d
                    JOIN customers c ON c.id = d.customer_id
                    WHERE d.id = :depositId
                    """)
                    .setParameter("depositId", entry.getDepositId())
                    .setMaxResults(1)
                    .getResultList();
            if (!rows.isEmpty() && rows.getFirst() != null) {
                return rows.getFirst().toString();
            }
        }
        if (entry.getRentalContractId() != null) {
            List<?> rows = entityManager.createNativeQuery("""
                    SELECT c.full_name
                    FROM rental_contracts r
                    JOIN customers c ON c.id = r.primary_customer_id
                    WHERE r.id = :rentalId
                    """)
                    .setParameter("rentalId", entry.getRentalContractId())
                    .setMaxResults(1)
                    .getResultList();
            if (!rows.isEmpty() && rows.getFirst() != null) {
                return rows.getFirst().toString();
            }
        }
        return EMPTY_FALLBACK;
    }

    private String buildNoteText(CashEntry entry, TransferInfo transferInfo) {
        String rawNote = entry.getNote();
        if (transferInfo != null) {
            if (rawNote != null && !rawNote.isBlank()) {
                return transferInfo.summary() + " — " + rawNote.trim();
            }
            return transferInfo.summary();
        }
        return nonBlankOrFallback(rawNote);
    }

    private String formatPaymentMethod(String method) {
        if (method == null || method.isBlank()) {
            return EMPTY_FALLBACK;
        }
        return switch (method.trim().toUpperCase(Locale.ROOT)) {
            case "CASH" -> "Tiền mặt";
            case "BANK_TRANSFER" -> "Chuyển khoản ngân hàng";
            case "E_WALLET" -> "Ví điện tử";
            default -> method;
        };
    }

    private String nonBlankOrFallback(String value) {
        return (value == null || value.isBlank()) ? EMPTY_FALLBACK : value.trim();
    }

    private record TransferInfo(String fromSource, String toSource, String summary) {}
}
