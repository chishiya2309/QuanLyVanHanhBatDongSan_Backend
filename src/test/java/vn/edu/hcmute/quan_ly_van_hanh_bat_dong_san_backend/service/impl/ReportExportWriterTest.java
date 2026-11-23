package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringLeaseReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto.RoomItem;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ReportExportLimitException;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.regex.Pattern;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest.Format.*;

class ReportExportWriterTest {
    @Test
    void enforcesBothFormatsRowLimits() {
        var writer = new ReportExportWriter(10000, 2000, 100, 20 * 1024 * 1024);
        assertDoesNotThrow(() -> writer.checkRows(XLSX, 10000));
        assertDoesNotThrow(() -> writer.checkRows(PDF, 2000));
        assertThrows(ReportExportLimitException.class, () -> writer.checkRows(XLSX, 10001));
        assertThrows(ReportExportLimitException.class, () -> writer.checkRows(PDF, 2001));
    }

    @Test
    void enforcesActualPdfPageLimitIndependentlyOfRows() throws Exception {
        var report = report(60);
        byte[] pdf = new ReportExportWriter(10000, 2000, 100, 20 * 1024 * 1024).write(PDF, report);
        try (var document = Loader.loadPDF(pdf)) {
            int pages = document.getNumberOfPages();
            assertTrue(pages > 1);
            assertDoesNotThrow(() -> new ReportExportWriter(10000, 2000, pages, 20 * 1024 * 1024).write(PDF, report));
            assertThrows(ReportExportLimitException.class,
                    () -> new ReportExportWriter(10000, 2000, pages - 1, 20 * 1024 * 1024).write(PDF, report));
        }
    }

    @Test
    void enforcesByteLimitBeforeReturningEitherFormat() throws Exception {
        var report = report(0);
        for (var format : List.of(XLSX, PDF)) {
            assertThrows(ReportExportLimitException.class,
                    () -> new ReportExportWriter(10000, 2000, 100, 1).write(format, report));
        }
    }

    @Test
    void usesBusinessLabelsInBothFormats() throws Exception {
        var report = report(1);
        var writer = new ReportExportWriter(10000, 2000, 100, 20 * 1024 * 1024);
        var useCaseCode = Pattern.compile("UC(?:69|70|71|72)");
        var formatter = new DataFormatter();
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(writer.write(XLSX, report)))) {
            for (var sheet : workbook) {
                assertFalse(useCaseCode.matcher(sheet.getSheetName()).find());
                for (var row : sheet) {
                    for (var cell : row) {
                        String label = formatter.formatCellValue(cell);
                        assertFalse(useCaseCode.matcher(label).find(), label);
                    }
                }
            }
        }
        try (var document = Loader.loadPDF(writer.write(PDF, report))) {
            String content = new PDFTextStripper().getText(document);
            assertTrue(content.contains("Phòng đang cho thuê"));
            assertFalse(useCaseCode.matcher(content).find());
        }
    }

    private static ReportExportData report(int rooms) {
        var day = LocalDate.of(2026, 10, 21);
        var now = Instant.parse("2026-10-21T01:00:00Z");
        var leases = new ExpiringLeaseReport(day, now,
                new ExpiringLeaseReport.AppliedFilter(null, null, day, day, true, "daysRemaining,asc"),
                new ExpiringLeaseReport.Kpi(0, 0, 0), List.of(), null, List.of());
        var occupancy = new OccupancyAnalysis(day, now, day, day, rooms, rooms, 0, rooms, 0, null,
                OccupancyAnalysis.DataStatus.COMPLETE, List.of(), List.of(),
                OccupancyAnalysis.TrendStatus.MISSING_DATA, null, List.of());
        var room = new RoomItem(null, "0001", "=Phòng có dấu", null, "Tòa nhà", null, "Khu vực",
                BigDecimal.TEN, BigDecimal.TEN, null);
        return new ReportExportData("Khu vực", "Tòa nhà", rooms, 0, null, BigDecimal.ZERO, List.of(),
                Collections.nCopies(rooms, room), List.of(), leases, occupancy);
    }
}
