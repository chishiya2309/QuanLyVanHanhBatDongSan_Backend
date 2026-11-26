package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import fr.opensagres.poi.xwpf.converter.pdf.PdfConverter;
import fr.opensagres.poi.xwpf.converter.pdf.PdfOptions;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDField;
import org.apache.poi.util.Units;
import org.apache.poi.xwpf.usermodel.*;
import org.apache.xmlbeans.XmlCursor;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRow;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentData;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Core document rendering and interpolation engine (UC78).
 * Interpolates variables and repeating tables into DOCX/PDF templates
 * and converts to PDF or DOCX output formats.
 */
@Slf4j
@Component
public class DocumentGenerator {

    private static final Pattern UNRESOLVED_PATTERN = Pattern.compile("\\{[^\\{\\}\\r\\n]+\\}");

    private final VietnameseFontProvider fontProvider;

    public DocumentGenerator(VietnameseFontProvider fontProvider) {
        this.fontProvider = fontProvider;
    }

    public byte[] generate(byte[] templateBytes, String fileType, DocumentData data, String targetFormat) {
        if (templateBytes == null || templateBytes.length == 0) {
            throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_CORRUPTED);
        }

        String lowerType = fileType != null ? fileType.toLowerCase() : "";
        boolean isDocx = lowerType.contains("docx");
        boolean isPdf = lowerType.contains("pdf");

        if (isDocx) {
            return generateFromDocx(templateBytes, data, targetFormat);
        } else if (isPdf) {
            return generateFromPdf(templateBytes, data);
        } else {
            // Auto detect
            if (templateBytes.length >= 4 && templateBytes[0] == 0x50 && templateBytes[1] == 0x4B) {
                return generateFromDocx(templateBytes, data, targetFormat);
            } else {
                return generateFromPdf(templateBytes, data);
            }
        }
    }

    private byte[] generateFromDocx(byte[] templateBytes, DocumentData data, String targetFormat) {
        try (InputStream in = new ByteArrayInputStream(templateBytes);
             XWPFDocument document = new XWPFDocument(in)) {

            Map<String, String> values = data.getValues() != null ? data.getValues() : Collections.emptyMap();
            Map<String, List<Map<String, String>>> tables = data.getTables() != null ? data.getTables() : Collections.emptyMap();
            Map<String, byte[]> images = data.getImages() != null ? data.getImages() : Collections.emptyMap();

            // 1. Process Main Body Elements (Paragraphs and Tables in strict document order)
            for (IBodyElement elem : document.getBodyElements()) {
                if (elem instanceof XWPFParagraph p) {
                    replaceInParagraph(p, values, images);
                } else if (elem instanceof XWPFTable table) {
                    processTable(table, values, tables, images);
                }
            }

            // 2. Process Headers & Footers
            for (XWPFHeader header : document.getHeaderList()) {
                for (XWPFParagraph p : header.getParagraphs()) {
                    replaceInParagraph(p, values, images);
                }
            }
            for (XWPFFooter footer : document.getFooterList()) {
                for (XWPFParagraph p : footer.getParagraphs()) {
                    replaceInParagraph(p, values, images);
                }
            }

            // Target format decision
            boolean exportPdf = "PDF".equalsIgnoreCase(targetFormat);
            if (exportPdf) {
                if (document.getStyle() == null) {
                    document.createStyles();
                }
                var body = document.getDocument().getBody();
                var sectPr = body.isSetSectPr() ? body.getSectPr() : body.addNewSectPr();
                if (!sectPr.isSetPgSz()) {
                    var pgSz = sectPr.addNewPgSz();
                    pgSz.setW(java.math.BigInteger.valueOf(11906));
                    pgSz.setH(java.math.BigInteger.valueOf(16838));
                }
                for (XWPFTable table : document.getTables()) {
                    ensureTableGrid(table);
                }
                ByteArrayOutputStream syncedDocx = new ByteArrayOutputStream();
                document.write(syncedDocx);
                try (XWPFDocument pdfDoc = new XWPFDocument(new ByteArrayInputStream(syncedDocx.toByteArray()))) {
                    ByteArrayOutputStream pdfOut = new ByteArrayOutputStream();
                    PdfOptions options = PdfOptions.create();
                    options.fontEncoding("Identity-H");
                    options.fontProvider(fontProvider);
                    PdfConverter.getInstance().convert(pdfDoc, pdfOut, options);
                    return pdfOut.toByteArray();
                }
            } else {
                ByteArrayOutputStream docxOut = new ByteArrayOutputStream();
                document.write(docxOut);
                return docxOut.toByteArray();
            }

        } catch (Exception e) {
            log.error("Lỗi khi kết xuất tệp từ mẫu Word (.docx): {}", e.getMessage(), e);
            throw new RuntimeException(DocumentMessages.DOCUMENT_RENDER_FAILED + ": " + e.getMessage(), e);
        }
    }

    private static void ensureTableGrid(XWPFTable table) {
        var ctTbl = table.getCTTbl();
        var grid = ctTbl.getTblGrid();
        if (grid == null) {
            grid = ctTbl.addNewTblGrid();
        }
        if (grid.getGridColList().isEmpty() && !table.getRows().isEmpty()) {
            int cols = table.getRow(0).getTableCells().size();
            for (int i = 0; i < cols; i++) {
                grid.addNewGridCol().setW(java.math.BigInteger.valueOf(2400));
            }
        }
    }

    private void processTable(XWPFTable table, Map<String, String> values,
                              Map<String, List<Map<String, String>>> tables, Map<String, byte[]> images) {
        List<XWPFTableRow> rows = new ArrayList<>(table.getRows());
        int rowIndex = 0;

        while (rowIndex < table.getRows().size()) {
            XWPFTableRow row = table.getRow(rowIndex);
            String rowText = getRowText(row);

            // Check if this row is a template for repeating table items
            String matchedTableKey = findMatchingTableKey(rowText, tables);

            if (matchedTableKey != null && tables.get(matchedTableKey) != null && !tables.get(matchedTableKey).isEmpty()) {
                List<Map<String, String>> dataRows = tables.get(matchedTableKey);

                // Insert new rows for each data item
                CTRow ctRow = row.getCtRow();
                for (Map<String, String> itemData : dataRows) {
                    XmlCursor cursor = ctRow.newCursor();
                    XWPFTableRow newRow = table.insertNewTableRow(rowIndex);
                    newRow.getCtRow().set(ctRow.copy());

                    // Replace placeholders in the new cloned row
                    Map<String, String> rowValues = new HashMap<>(values);
                    rowValues.putAll(itemData);
                    for (XWPFTableCell cell : newRow.getTableCells()) {
                        for (XWPFParagraph p : cell.getParagraphs()) {
                            replaceInParagraph(p, rowValues, images);
                        }
                    }
                    rowIndex++;
                }

                // Remove the prototype row
                table.removeRow(rowIndex);
            } else {
                // Normal row: interpolate variables in all cells
                for (XWPFTableCell cell : row.getTableCells()) {
                    for (XWPFParagraph p : cell.getParagraphs()) {
                        replaceInParagraph(p, values, images);
                    }
                }
                rowIndex++;
            }
        }
    }

    private String findMatchingTableKey(String rowText, Map<String, List<Map<String, String>>> tables) {
        if (rowText == null || rowText.isEmpty()) return null;
        for (String tableKey : tables.keySet()) {
            List<Map<String, String>> dataRows = tables.get(tableKey);
            if (dataRows != null && !dataRows.isEmpty()) {
                Map<String, String> firstItem = dataRows.get(0);
                for (String colKey : firstItem.keySet()) {
                    if (rowText.contains("{" + colKey + "}")) {
                        return tableKey;
                    }
                }
            }
        }
        return null;
    }

    private String getRowText(XWPFTableRow row) {
        StringBuilder sb = new StringBuilder();
        for (XWPFTableCell cell : row.getTableCells()) {
            sb.append(cell.getText()).append(" ");
        }
        return sb.toString();
    }

    private void replaceInParagraph(XWPFParagraph paragraph, Map<String, String> values, Map<String, byte[]> images) {
        String fullText = paragraph.getText();
        if (fullText == null || !fullText.contains("{")) {
            return;
        }

        List<XWPFRun> runs = paragraph.getRuns();
        if (runs == null || runs.isEmpty()) {
            return;
        }

        if (images != null && !images.isEmpty()) {
            for (Map.Entry<String, byte[]> imgEntry : images.entrySet()) {
                String token = "{" + imgEntry.getKey() + "}";
                byte[] imgBytes = imgEntry.getValue();
                if (imgBytes != null && imgBytes.length > 0 && fullText.contains(token)) {
                    for (XWPFRun run : runs) {
                        String text = run.getText(0);
                        if (text != null && text.contains(token)) {
                            run.setText(text.replace(token, ""), 0);
                            try (InputStream imgIn = new ByteArrayInputStream(imgBytes)) {
                                run.addPicture(imgIn, Document.PICTURE_TYPE_PNG, imgEntry.getKey() + ".png",
                                        Units.toEMU(120), Units.toEMU(120));
                            } catch (Exception ex) {
                                log.warn("Failed to embed image placeholder {}", token, ex);
                            }
                            fullText = paragraph.getText();
                            break;
                        }
                    }
                }
            }
        }

        // Phase 1: Try run-level replacement if placeholder is fully within a run
        // This preserves the exact individual font, style, and size of every run!
        for (XWPFRun run : runs) {
            String text = run.getText(0);
            if (text != null && text.contains("{")) {
                String replaced = replaceTokens(text, values);
                if (!replaced.equals(text)) {
                    run.setText(replaced, 0);
                }
            }
        }

        // Phase 2: If paragraph still has placeholders split across adjacent runs by Word
        String remainingText = paragraph.getText();
        if (remainingText != null && remainingText.contains("{")) {
            String finalReplaced = replaceTokens(remainingText, values);
            finalReplaced = UNRESOLVED_PATTERN.matcher(finalReplaced).replaceAll("---");

            runs.get(0).setText(finalReplaced, 0);
            for (int i = runs.size() - 1; i > 0; i--) {
                paragraph.removeRun(i);
            }
            return;
        }

        // Phase 3: Clean any unresolved placeholders inside existing runs
        for (XWPFRun run : runs) {
            String text = run.getText(0);
            if (text != null && text.contains("{")) {
                run.setText(UNRESOLVED_PATTERN.matcher(text).replaceAll("---"), 0);
            }
        }
    }

    private String replaceTokens(String text, Map<String, String> values) {
        String replaced = text;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue() != null && !entry.getValue().trim().isEmpty()
                    ? entry.getValue().trim()
                    : "---";
            String token = "{" + key + "}";
            if (replaced.contains(token)) {
                replaced = replaced.replace(token, val);
            }
            // Variations with space like { key } or {key } or {thang _nay}
            String spacedToken1 = "{" + key.replace("_", " _") + "}";
            if (replaced.contains(spacedToken1)) {
                replaced = replaced.replace(spacedToken1, val);
            }
            String spacedToken2 = "{ " + key + "}";
            if (replaced.contains(spacedToken2)) {
                replaced = replaced.replace(spacedToken2, val);
            }
            String spacedToken3 = "{" + key + " }";
            if (replaced.contains(spacedToken3)) {
                replaced = replaced.replace(spacedToken3, val);
            }
        }
        return replaced;
    }

    private byte[] generateFromPdf(byte[] templateBytes, DocumentData data) {
        try (PDDocument doc = Loader.loadPDF(new RandomAccessReadBuffer(templateBytes));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Map<String, String> values = data.getValues() != null ? data.getValues() : Collections.emptyMap();
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();

            if (acroForm != null) {
                for (PDField field : acroForm.getFields()) {
                    String fieldName = field.getFullyQualifiedName();
                    // Check if field matches standard key or {key}
                    String matchedKey = findMatchedKey(fieldName, values);
                    if (matchedKey != null) {
                        String val = values.get(matchedKey);
                        field.setValue(val != null && !val.trim().isEmpty() ? val : "---");
                    }
                }
                acroForm.flatten();
            }

            doc.save(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi kết xuất tệp từ mẫu PDF: {}", e.getMessage(), e);
            throw new RuntimeException(DocumentMessages.DOCUMENT_RENDER_FAILED + ": " + e.getMessage(), e);
        }
    }

    private String findMatchedKey(String fieldName, Map<String, String> values) {
        if (values.containsKey(fieldName)) return fieldName;
        String clean = fieldName.replaceAll("[{}]", "").trim();
        if (values.containsKey(clean)) return clean;
        return null;
    }
}
