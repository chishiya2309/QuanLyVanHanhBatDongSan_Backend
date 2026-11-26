package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface InvoiceDraftService {
    enum Status { COMPLETE, INCOMPLETE, INVALID }
    enum Kind { FEE, DISCOUNT, RENT_DISCOUNT }
    record ManualLine(UUID id, String name, Kind kind, BigDecimal quantity, BigDecimal unitPrice,
                      BigDecimal amount, String reason) {}
    record Line(String key, InvoiceIssuanceService.Line value) {}
    record Issue(String code, Status status, String source, String message) {}
    record Calculation(Status status, Long total, Long subtotal, List<Line> lines,
                       List<Issue> issues, String sourceFingerprint, Map<String, String> sourceVersions, List<ManualLine> manualLines) {}
    record Review(long version, LocalDate dueDate, boolean requiresRecalculation, boolean stale, boolean canIssue,
                  String message, List<String> changedSources, Calculation calculation) {}
    record Change(String key, Line before, Line after) {}
    record Preview(long version, Calculation calculation, List<Change> changes, Long totalDelta) {}
    record BatchItem(UUID periodId, UUID invoiceId, String status, String message) {}
    record Batch(List<BatchItem> items, Map<String, Long> counts) {}
    record Preflight(UUID periodId, UUID invoiceId, LocalDate dueDate, Status calculationStatus, List<Issue> issues, String message) {}

    void setRentWaiver(UUID period, boolean active, String reason);
    void configurePaymentTerm(UUID contract, Integer days);
    BatchItem create(UUID period, LocalDate dueDate, boolean confirmPastDue);
    BatchItem createForSystem(UUID hostId, UUID hostAccountId, UUID period);
    Review review(UUID invoice);
    Preview preview(UUID invoice);
    Review confirm(UUID invoice, long version, String fingerprint);
    Review edit(UUID invoice, long version, LocalDate dueDate, boolean confirmPastDue,
                List<ManualLine> manualLines, List<UUID> removeManualLineIds, String reason);
    void delete(UUID invoice, long version);
    Batch batch(List<UUID> periods);
    List<Preflight> preflight(List<UUID> periods);
    Map<String, Object> defaults(UUID period);
    List<Map<String, Object>> schedule(UUID building, UUID room, LocalDate from, LocalDate to, String status);
}
