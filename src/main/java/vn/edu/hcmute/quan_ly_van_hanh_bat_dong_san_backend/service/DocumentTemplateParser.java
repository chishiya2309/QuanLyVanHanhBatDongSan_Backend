package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDField;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
public class DocumentTemplateParser {

    private static final Pattern VARIABLE_PATTERN = Pattern.compile("\\{([a-zA-Z0-9_\\s]+)\\}");

    public List<String> extractVariables(byte[] fileBytes, String filename) {
        if (fileBytes == null || fileBytes.length == 0) {
            throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_INVALID_FORMAT);
        }

        String lowerName = (filename != null) ? filename.toLowerCase() : "";
        Set<String> variables = new LinkedHashSet<>();

        if (lowerName.endsWith(".docx")) {
            extractDocxVariables(fileBytes, variables);
        } else if (lowerName.endsWith(".pdf")) {
            extractPdfVariables(fileBytes, variables);
        } else {
            if (isDocx(fileBytes)) {
                extractDocxVariables(fileBytes, variables);
            } else if (isPdf(fileBytes)) {
                extractPdfVariables(fileBytes, variables);
            } else {
                throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_INVALID_FORMAT);
            }
        }

        return new ArrayList<>(variables);
    }

    private void extractDocxVariables(byte[] bytes, Set<String> variables) {
        try (InputStream in = new ByteArrayInputStream(bytes);
             XWPFDocument document = new XWPFDocument(in)) {

            // 1. Quét toàn bộ phần thân văn bản theo đúng thứ tự xuất hiện (Paragraphs & Tables xen kẽ)
            for (IBodyElement elem : document.getBodyElements()) {
                if (elem instanceof XWPFParagraph p) {
                    scanText(p.getText(), variables);
                } else if (elem instanceof XWPFTable table) {
                    for (XWPFTableRow row : table.getRows()) {
                        for (XWPFTableCell cell : row.getTableCells()) {
                            for (XWPFParagraph cp : cell.getParagraphs()) {
                                scanText(cp.getText(), variables);
                            }
                        }
                    }
                }
            }

            // 2. Quét Header & Footer
            for (XWPFHeader header : document.getHeaderList()) {
                for (XWPFParagraph p : header.getParagraphs()) {
                    scanText(p.getText(), variables);
                }
            }
            for (XWPFFooter footer : document.getFooterList()) {
                for (XWPFParagraph p : footer.getParagraphs()) {
                    scanText(p.getText(), variables);
                }
            }

        } catch (Exception e) {
            log.error("Lỗi khi phân tích tệp Word .docx: {}", e.getMessage(), e);
            throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_CORRUPTED);
        }
    }

    private void extractPdfVariables(byte[] bytes, Set<String> variables) {
        try (PDDocument document = Loader.loadPDF(new RandomAccessReadBuffer(bytes))) {
            // 1. Quét AcroForm fields
            PDAcroForm acroForm = document.getDocumentCatalog().getAcroForm();
            if (acroForm != null) {
                for (PDField field : acroForm.getFields()) {
                    scanText(field.getFullyQualifiedName(), variables);
                    if (field.getValueAsString() != null) {
                        scanText(field.getValueAsString(), variables);
                    }
                }
            }

            // 2. Quét luồng text của tất cả các trang
            PDFTextStripper stripper = new PDFTextStripper();
            String fullText = stripper.getText(document);
            scanText(fullText, variables);

        } catch (Exception e) {
            log.error("Lỗi khi phân tích tệp PDF: {}", e.getMessage(), e);
            throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_CORRUPTED);
        }
    }

    private void scanText(String text, Set<String> variables) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Matcher matcher = VARIABLE_PATTERN.matcher(text);
        while (matcher.find()) {
            variables.add(matcher.group(0)); // e.g. "{ten_khach_thue}"
        }
    }

    private boolean isDocx(byte[] bytes) {
        // ZIP magic bytes: PK\x03\x04
        return bytes.length >= 4 &&
                bytes[0] == 0x50 && bytes[1] == 0x4B &&
                bytes[2] == 0x03 && bytes[3] == 0x04;
    }

    private boolean isPdf(byte[] bytes) {
        // PDF magic bytes: %PDF
        return bytes.length >= 4 &&
                bytes[0] == '%' && bytes[1] == 'P' &&
                bytes[2] == 'D' && bytes[3] == 'F';
    }
}
