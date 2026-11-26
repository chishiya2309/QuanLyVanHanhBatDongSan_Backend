package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest.Format;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ReportExportLimitException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

@Component
class ReportExportWriter {
    private static final String TITLE = "Báo cáo tổng hợp bất động sản";
    private static final String EMPTY = "Không có dữ liệu phù hợp với phạm vi lọc đã chọn.";
    private final int xlsxRows;
    private final int pdfRows;
    private final int pdfPages;
    private final int maxBytes;

    ReportExportWriter(@Value("${reports.export.xlsx-max-rows}") int xlsxRows,
                       @Value("${reports.export.pdf-max-rows}") int pdfRows,
                       @Value("${reports.export.pdf-max-pages}") int pdfPages,
                       @Value("${reports.export.max-bytes}") int maxBytes) {
        if (xlsxRows < 1 || pdfRows < 1 || pdfPages < 1 || maxBytes < 1) {
            throw new IllegalArgumentException("Report export limits must be positive");
        }
        this.xlsxRows = xlsxRows;
        this.pdfRows = pdfRows;
        this.pdfPages = pdfPages;
        this.maxBytes = maxBytes;
    }

    void checkRows(Format format, long rows) {
        int limit = format == Format.PDF ? pdfRows : xlsxRows;
        if (rows > limit) {
            throw exceeded(format, "tối đa " + limit + " dòng chi tiết");
        }
    }

    byte[] write(Format format, ReportExportData data) throws IOException {
        return write(format, TITLE, tables(data), false);
    }

    byte[] write(Format format, String title, List<Table> tables, boolean financial) throws IOException {
        var output = new LimitedOutput(format);
        if (format == Format.XLSX) {
            writeXlsx(tables, output, financial);
        } else {
            writePdf(tables, output, title, financial);
        }
        return output.bytes.toByteArray();
    }

    private static List<Table> tables(ReportExportData data) {
        var occupancy = data.occupancy();
        var leases = data.leases();
        var overview = new Table("Tổng quan", "Thông tin và KPI", "Giá trị");
        overview.add("Báo cáo", TITLE);
        overview.add("Thời điểm tạo", occupancy.generatedAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toString());
        overview.add("Ngày nghiệp vụ", occupancy.asOfDate());
        overview.add("Khu vực", data.area());
        overview.add("Tòa nhà", data.building());
        overview.add("Khoảng ngày hết hạn hợp đồng", leases.filter().fromDate() + " đến " + leases.filter().toDate());
        overview.add("Bao gồm hợp đồng đã quá hạn trước khoảng ngày đã chọn", leases.filter().includesEarlierOverdue() ? "Có" : "Không");
        overview.add("Khoảng ngày phân tích xu hướng lấp đầy", occupancy.fromDate() + " đến " + occupancy.toDate());
        overview.add("Tổng số phòng", data.totalRooms());
        overview.add("Phòng đang cho thuê", data.occupiedRooms());
        overview.add("Phòng trống có thể khai thác", data.vacant().size());
        overview.add("Phòng không khả dụng", data.totalRooms() - data.occupiedRooms() - data.vacant().size());
        overview.add("Tỷ lệ phòng trống", rate(data.vacancyRate()));
        overview.add("Tiền thuê tiềm năng (VNĐ/tháng)", new Money(data.rentPotential()));
        overview.add("Hợp đồng sắp hết hạn", leases.kpi().expiringContracts());
        overview.add("Phòng có hợp đồng sắp hết hạn", leases.kpi().expiringRooms());
        overview.add("Hợp đồng quá hạn", leases.kpi().overdueContracts());
        overview.add("Phòng đang hoạt động", occupancy.activeRooms());
        overview.add("Phòng có hợp đồng thuê còn hiệu lực", occupancy.occupiedRooms());
        overview.add("Tỷ lệ lấp đầy", rate(occupancy.occupancyRate()));

        var rooms = new Table("Phòng trống", "Mã phòng", "Tên phòng", "Khu vực", "Tòa nhà", "Diện tích",
                "Giá thuê (VNĐ/tháng)", "Số ngày trống");
        for (var room : data.vacant()) {
            var rent = room.defaultRent();
            rooms.add(room.code(), room.name(), room.areaName(), room.buildingName(), room.area(),
                    rent != null && rent.signum() > 0 ? new Money(rent) : null,
                    room.daysVacant() == null ? "Chưa xác định" : room.daysVacant());
        }
        var vacancyByBuilding = new Table("Phòng trống theo tòa nhà", "Tòa nhà", "Số phòng trống", "Tiềm năng (VNĐ/tháng)");
        for (var building : data.vacancyByBuilding()) {
            vacancyByBuilding.add(building.buildingName(), building.availableVacantRooms(),
                    new Money(building.vacantRentPotential()));
        }

        var expiry = new Table("Hợp đồng sắp hết hạn", "Nhóm", "Mã hợp đồng", "Mã phòng", "Tòa nhà",
                "Ngày hết hạn hiệu lực", "Số ngày còn lại", "Tình trạng");
        for (var group : leases.expiryGroups()) {
            String label = switch (group.bucket()) {
                case OVERDUE -> "Quá hạn chưa xử lý";
                case DAYS_0_TO_7 -> "Trong 7 ngày";
                case DAYS_8_TO_30 -> "8–30 ngày";
                case OVER_30 -> "Trên 30 ngày";
            };
            overview.add("Hợp đồng – " + label, group.total());
            for (var lease : group.items()) {
                expiry.add(label, lease.contractNumber(), lease.roomCode(), lease.buildingName(),
                        lease.effectiveEndDate(), lease.daysRemaining(), lease.handoverStatus());
            }
        }

        var buildings = new Table("Tỷ lệ lấp đầy", "Khu vực", "Tòa nhà", "Tổng số phòng", "Phòng hoạt động",
                "Phòng có hợp đồng hiệu lực", "Tỷ lệ lấp đầy");
        for (var building : occupancy.byBuilding()) {
            buildings.add(building.areaName(), building.buildingName(), building.totalRooms(), building.activeRooms(),
                    building.occupiedRooms(), rate(building.rate()));
        }
        var trend = new Table("Xu hướng", "Tháng", "Tỷ lệ lấp đầy", "Chất lượng dữ liệu", "Tháng chưa kết thúc");
        for (var point : occupancy.series()) {
            String status = switch (point.dataStatus()) {
                case COMPLETE -> "Đủ dữ liệu";
                case MISSING_DATA -> "Thiếu bằng chứng";
                case NO_ACTIVE_ROOM_DAYS -> "Không có ngày phòng hoạt động";
            };
            trend.add(point.month(), rate(point.occupancyRate()), status, point.partialMonth() ? "Có" : "Không");
        }

        var notes = new Table("Ghi chú", "Phạm vi", "Nội dung", "Số trường hợp");
        notes.add("Phòng trống", "Tiền thuê tiềm năng ước tính theo giá niêm yết, không phải doanh thu thực tế.", "");
        notes.add("Chất lượng dữ liệu", "N/A biểu thị chỉ số không xác định hoặc thiếu dữ liệu.", "");
        if (occupancy.series().stream().noneMatch(point -> point.occupancyRate() != null)) {
            notes.add("Tỷ lệ lấp đầy", "Chưa có đủ dữ liệu lịch sử để phân tích xu hướng tỷ lệ lấp đầy.", "");
        }
        for (var warning : data.vacancyWarnings()) {
            notes.add("Phòng trống", warningMessage(warning.code()), warning.count());
        }
        var leaseWarnings = new java.util.TreeMap<String, Integer>();
        leases.warnings().forEach(warning -> leaseWarnings.merge(warning.code(), 1, Integer::sum));
        leaseWarnings.forEach((code, count) -> notes.add("Hợp đồng sắp hết hạn", warningMessage(code), count));
        var occupancyWarnings = new java.util.TreeMap<String, Integer>();
        occupancy.warnings().forEach(warning -> occupancyWarnings.merge(warning.code(), warning.count(), Integer::sum));
        occupancyWarnings.forEach((code, count) -> notes.add("Tỷ lệ lấp đầy", warningMessage(code), count));
        return List.of(overview, rooms, vacancyByBuilding, expiry, buildings, trend, notes);
    }

    private static String warningMessage(String code) {
        return switch (code) {
            case "INVALID_DEFAULT_RENT" -> "Giá thuê không hợp lệ hoặc bị thiếu, đã loại khỏi tổng tiền thuê tiềm năng.";
            case "UNKNOWN_VACANT_SINCE" -> "Chưa xác định được ngày bắt đầu đợt trống.";
            case "UNKNOWN_ROOM_STATUS" -> "Chưa đủ bằng chứng xác định phòng đang trống.";
            case "ROOM_STATE_CONFLICT" -> "Trạng thái phòng mâu thuẫn với dữ liệu nghiệp vụ.";
            case "AMBIGUOUS_TENANCY" -> "Chưa xác định được lần thuê tương ứng với hợp đồng.";
            case "INVALID_CONTRACT_PERIOD" -> "Thời hạn hợp đồng bị thiếu hoặc không hợp lệ.";
            case "OVERLAPPING_CONTRACTS" -> "Có hợp đồng bị trùng thời hạn.";
            case "VACANT_WITH_ACTIVE_CONTRACT" -> "Phòng trống có hợp đồng đang hiệu lực.";
            case "EXPIRED_ACTIVE_CONTRACT" -> "Hợp đồng đã hết hạn nhưng còn ở trạng thái hiệu lực.";
            case "UNAVAILABLE_WITH_EFFECTIVE_LEASE" -> "Phòng không khả dụng có hợp đồng thuê đang hiệu lực.";
            default -> code;
        };
    }

    private static Percent rate(BigDecimal value) {
        return value == null ? null : new Percent(value);
    }

    private static void writeXlsx(List<Table> tables, OutputStream output, boolean financial) throws IOException {
        var workbook = new SXSSFWorkbook(100);
        try (workbook) {
            workbook.setCompressTempFiles(true);
            var date = style(workbook, "dd/mm/yyyy");
            var percent = style(workbook, financial ? "0.0#%" : "0.0%");
            var money = style(workbook, financial ? "#,##0.## \"VNĐ\"" : "#,##0.##");
            var header = workbook.createCellStyle();
            var bold = workbook.createFont();
            bold.setBold(true);
            header.setFont(bold);
            var wrapped = workbook.createCellStyle();
            wrapped.setWrapText(true);

            for (var table : tables) {
                var sheet = workbook.createSheet(table.name());
                var headings = sheet.createRow(0);
                for (int column = 0; column < table.headers().size(); column++) {
                    var cell = headings.createCell(column);
                    cell.setCellValue(table.headers().get(column));
                    cell.setCellStyle(header);
                    sheet.setColumnWidth(column, (table.name().equals("Ghi chú") && column == 1 ? 72 : 29) * 256);
                }
                sheet.createFreezePane(0, 1);
                if (table.rows().isEmpty()) {
                    sheet.createRow(1).createCell(0).setCellValue(EMPTY);
                    continue;
                }
                for (int index = 0; index < table.rows().size(); index++) {
                    var row = sheet.createRow(index + 1);
                    var values = table.rows().get(index);
                    for (int column = 0; column < values.size(); column++) {
                        var cell = row.createCell(column);
                        switch (values.get(column)) {
                            case LocalDate value -> { cell.setCellValue(value); cell.setCellStyle(date); }
                            case Percent value -> {
                                cell.setCellValue(excelNumber(value.value().movePointLeft(2), financial));
                                cell.setCellStyle(percent);
                            }
                            case Money value -> {
                                cell.setCellValue(excelNumber(value.value(), financial));
                                cell.setCellStyle(money);
                            }
                            case Number value -> cell.setCellValue(value.doubleValue());
                            case null -> cell.setCellValue("N/A");
                            default -> {
                                cell.setCellValue(values.get(column).toString());
                                if (table.name().equals("Ghi chú")) {
                                    cell.setCellStyle(wrapped);
                                    row.setHeightInPoints(32);
                                }
                            }
                        }
                    }
                }
                sheet.setAutoFilter(new CellRangeAddress(0, table.rows().size(), 0, table.headers().size() - 1));
            }
            workbook.write(output);
        } finally {
            workbook.dispose();
        }
    }

    private static double excelNumber(BigDecimal value, boolean financial) {
        if (financial && value.stripTrailingZeros().precision() > 15) {
            throw new ReportExportLimitException("Số liệu vượt độ chính xác 15 chữ số của Excel. "
                    + "Vui lòng chọn PDF hoặc thu hẹp phạm vi.");
        }
        return value.doubleValue();
    }

    private static CellStyle style(Workbook workbook, String format) {
        var style = workbook.createCellStyle();
        style.setDataFormat(workbook.createDataFormat().getFormat(format));
        return style;
    }

    private void writePdf(List<Table> tables, OutputStream output, String title, boolean financial) throws IOException {
        try (var document = new PDDocument();
             var fontFile = new ClassPathResource("fonts/LiberationSans-Regular.ttf").getInputStream()) {
            var font = PDType0Font.load(document, fontFile);
            try (var layout = new PdfLayout(document, font, title, financial)) {
                for (var table : tables) {
                    layout.table(table);
                    if (financial && table.name().equals("Xu hướng dòng tiền")) layout.chart(table, 3, "Dòng tiền ròng");
                    if (financial && table.name().equals("Xu hướng lời lỗ")) layout.chart(table, 5, "Lợi nhuận quản trị");
                    if (financial && table.name().equals("Cơ cấu chi phí")) layout.chart(table, 4, "Chi phí ròng");
                }
            }
            document.save(output);
        }
    }

    private class PdfLayout implements AutoCloseable {
        private static final float WIDTH = PDRectangle.A4.getHeight();
        private static final float HEIGHT = PDRectangle.A4.getWidth();
        private static final float MARGIN = 32;
        private static final float LINE = 12;
        private static final float FONT_SIZE = 9;
        private final PDDocument document;
        private final PDType0Font font;
        private final String title;
        private final boolean financial;
        private final Map<Integer, Glyph> glyphs = new HashMap<>();
        private PDPageContentStream stream;
        private float y;

        PdfLayout(PDDocument document, PDType0Font font, String title, boolean financial) {
            this.document = document;
            this.font = font;
            this.title = title;
            this.financial = financial;
        }

        private void page() throws IOException {
            close();
            if (document.getNumberOfPages() >= pdfPages) {
                throw exceeded(Format.PDF, "tối đa " + pdfPages + " trang");
            }
            var page = new PDPage(new PDRectangle(WIDTH, HEIGHT));
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            text(title, MARGIN, HEIGHT - MARGIN, 14);
            text("Trang " + document.getNumberOfPages(), MARGIN, MARGIN, FONT_SIZE);
            y = HEIGHT - MARGIN - 26;
        }

        void table(Table table) throws IOException {
            float columnWidth = (WIDTH - 2 * MARGIN) / table.headers().size();
            var heading = table.headers().stream().map(value -> wrap(value, columnWidth - 8)).toList();
            if (stream == null || y < MARGIN + 80) {
                page();
            }
            section(table.name(), heading, columnWidth);
            if (table.rows().isEmpty()) {
                text(EMPTY, MARGIN + 4, y - LINE, FONT_SIZE);
                y -= 2 * LINE;
            }
            for (var values : table.rows()) {
                var cells = values.stream().map(value -> wrap(display(value, financial), columnWidth - 8)).toList();
                int total = cells.stream().mapToInt(List::size).max().orElse(1);
                for (int offset = 0; offset < total;) {
                    int lines = (int) ((y - MARGIN - 15) / LINE);
                    if (lines < 1 || offset == 0 && total > lines && total <= 30) {
                        page();
                        section(table.name(), heading, columnWidth);
                        lines = (int) ((y - MARGIN - 15) / LINE);
                    }
                    int count = Math.min(lines, total - offset);
                    row(cells, columnWidth, offset, count);
                    offset += count;
                }
            }
            y -= LINE;
        }

        void chart(Table table, int valueColumn, String label) throws IOException {
            var values = table.rows().stream().limit(12).toList();
            var scale = values.stream().map(row -> (Money) row.get(valueColumn))
                    .map(value -> value.value().abs()).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            if (scale.signum() == 0) return;
            if (y < MARGIN + (values.size() + 4) * LINE) page();
            text(label + " (VNĐ)" + (table.rows().size() > 12 ? " – 12 mục đầu" : ""), MARGIN, y, 11);
            y -= 2 * LINE;
            float baseline = WIDTH / 2;
            for (var row : values) {
                var value = ((Money) row.get(valueColumn)).value();
                float length = value.divide(scale, 6, RoundingMode.HALF_UP).floatValue() * 180;
                var name = wrap(display(row.getFirst(), true), 130).getFirst();
                text(name, MARGIN, y, FONT_SIZE);
                if (length != 0) {
                    stream.addRect(baseline + Math.min(0, length), y - 1, Math.abs(length), 6);
                    stream.fill();
                }
                text(value.toPlainString(), baseline + 187, y, FONT_SIZE);
                y -= LINE;
            }
            y -= LINE;
        }

        private void section(String title, List<List<String>> heading, float columnWidth) throws IOException {
            text(title, MARGIN, y, 11);
            y -= LINE;
            row(heading, columnWidth, 0, heading.stream().mapToInt(List::size).max().orElse(1));
        }

        private void row(List<List<String>> cells, float width, int offset, int lines) throws IOException {
            float height = lines * LINE + 4;
            for (int column = 0; column < cells.size(); column++) {
                float x = MARGIN + width * column;
                stream.addRect(x, y - height, width, height);
                stream.stroke();
                var cell = cells.get(column);
                for (int line = 0; line < lines && offset + line < cell.size(); line++) {
                    text(cell.get(offset + line), x + 4, y - LINE * (line + 1), FONT_SIZE);
                }
            }
            y -= height;
        }

        private List<String> wrap(String value, float width) {
            var lines = new ArrayList<String>();
            var line = new StringBuilder();
            float used = 0;
            for (int offset = 0; offset < value.length();) {
                int codePoint = value.codePointAt(offset);
                offset += Character.charCount(codePoint);
                var glyph = glyphs.computeIfAbsent(codePoint, this::measureGlyph);
                if (used + glyph.width() > width) {
                    lines.add(line.toString());
                    line.setLength(0);
                    used = 0;
                }
                line.append(glyph.value());
                used += glyph.width();
            }
            lines.add(line.toString());
            return lines;
        }

        private Glyph measureGlyph(int codePoint) {
            String value = Character.isISOControl(codePoint) ? " " : Character.toString(codePoint);
            try {
                return new Glyph(value, font.getStringWidth(value) * FONT_SIZE / 1000);
            } catch (IllegalArgumentException _) {
                return new Glyph("?", FONT_SIZE);
            } catch (IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
        }

        private void text(String value, float x, float baseline, float size) throws IOException {
            stream.beginText();
            stream.setFont(font, size);
            stream.newLineAtOffset(x, baseline);
            stream.showText(value);
            stream.endText();
        }

        @Override
        public void close() throws IOException {
            if (stream != null) {
                var current = stream;
                stream = null;
                current.close();
            }
        }
    }

    private static String display(Object value, boolean financial) {
        return switch (value) {
            case null -> "N/A";
            case LocalDate date when financial -> date.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu"));
            case Percent percent -> (financial ? percent.value() : percent.value().setScale(1, RoundingMode.HALF_UP)).toPlainString() + "%";
            case Money money when financial -> money.value().toPlainString();
            case Money money -> java.text.NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(money.value());
            default -> value.toString();
        };
    }

    private static ReportExportLimitException exceeded(Format format, String reason) {
        String guidance = format == Format.PDF ? " hoặc chọn Excel" : "";
        return new ReportExportLimitException("Vượt giới hạn xuất " + format + " (" + reason
                + "). Vui lòng thu hẹp phạm vi" + guidance + ".");
    }

    private class LimitedOutput extends OutputStream {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final Format format;

        LimitedOutput(Format format) {
            this.format = format;
        }

        @Override
        public void write(int value) {
            check(1);
            bytes.write(value);
        }

        @Override
        public void write(byte[] value, int offset, int length) {
            check(length);
            bytes.write(value, offset, length);
        }

        private void check(int length) {
            if (length > maxBytes - bytes.size()) {
                throw exceeded(format, "tối đa " + maxBytes + " byte");
            }
        }
    }

    private record Glyph(String value, float width) {}
    record Percent(BigDecimal value) {}
    record Money(BigDecimal value) {}

    record Table(String name, List<String> headers, List<List<Object>> rows) {
        Table(String name, String... headers) {
            this(name, List.of(headers), new ArrayList<>());
        }

        void add(Object... values) {
            rows.add(Arrays.asList(values));
        }
    }
}
