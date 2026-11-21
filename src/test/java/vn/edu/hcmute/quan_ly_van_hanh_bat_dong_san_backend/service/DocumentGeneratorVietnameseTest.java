package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentData;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentGeneratorVietnameseTest {

    @Test
    @DisplayName("DOCX sang PDF phải giữ nguyên toàn bộ dấu tiếng Việt (Unicode / Identity-H)")
    void testVietnameseDocxToPdfConversion() throws Exception {
        // 1. Tạo file Word giả lập chứa ký tự tiếng Việt và placeholder
        byte[] docxBytes;
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.createStyles();
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr sectPr = doc.getDocument().getBody().addNewSectPr();
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz pageSz = sectPr.addNewPgSz();
            pageSz.setW(java.math.BigInteger.valueOf(11906));
            pageSz.setH(java.math.BigInteger.valueOf(16838));

            XWPFParagraph p1 = doc.createParagraph();
            XWPFRun r1 = p1.createRun();
            r1.setText("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM");
            r1.setFontFamily("Times New Roman");
            r1.setBold(true);

            XWPFParagraph p2 = doc.createParagraph();
            XWPFRun r2 = p2.createRun();
            r2.setText("Độc lập – Tự do – Hạnh phúc");
            r2.setFontFamily("Times New Roman");

            XWPFParagraph p3 = doc.createParagraph();
            XWPFRun r3 = p3.createRun();
            r3.setText("HỢP ĐỒNG ĐẶT CỌC THUÊ PHÒNG: {ma_hop_dong}");
            r3.setFontFamily("Times New Roman");
            r3.setBold(true);

            XWPFParagraph p4 = doc.createParagraph();
            XWPFRun r4 = p4.createRun();
            r4.setText("Hôm nay, ngày {ngay} tháng {thang _nay} năm {nam}, bên B: {ten_khach}");
            r4.setFontFamily("Times New Roman");

            doc.write(out);
            docxBytes = out.toByteArray();
        }

        // 2. Dữ liệu thay thế
        Map<String, String> values = new HashMap<>();
        values.put("ma_hop_dong", "HDDC-2026-001");
        values.put("ngay", "20");
        values.put("thang _nay", "11");
        values.put("nam", "2026");
        values.put("ten_khach", "Nguyễn Văn Đạt - Bảo Vệ");

        DocumentData data = DocumentData.builder()
                .values(values)
                .build();

        // 3. Khởi tạo engine
        VietnameseFontProvider fontProvider = new VietnameseFontProvider();
        DocumentGenerator generator = new DocumentGenerator(fontProvider);

        // 4. Sinh file PDF
        byte[] pdfBytes = generator.generate(docxBytes, "docx", data, "PDF");
        assertThat(pdfBytes).isNotEmpty();

        // 5. Đọc text từ PDF và kiểm tra tính toàn vẹn của ký tự tiếng Việt
        try (PDDocument pdfDoc = Loader.loadPDF(new RandomAccessReadBuffer(pdfBytes))) {
            PDFTextStripper stripper = new PDFTextStripper();
            String pdfText = stripper.getText(pdfDoc);

            System.out.println("=== PDF EXTRACTED TEXT ===");
            System.out.println(pdfText);
            System.out.println("==========================");

            // Kiểm tra các từ tiếng Việt có dấu phức tạp
            assertThat(pdfText).contains("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM");
            assertThat(pdfText).contains("Độc lập");
            assertThat(pdfText).contains("Tự do");
            assertThat(pdfText).contains("Hạnh phúc");
            assertThat(pdfText).contains("HỢP ĐỒNG ĐẶT CỌC THUÊ PHÒNG");
            assertThat(pdfText).contains("HDDC-2026-001");
            assertThat(pdfText).contains("Nguyễn Văn Đạt - Bảo Vệ");
        }
    }

    @Test
    @DisplayName("Kiểm tra kết xuất trực tiếp tệp mẫu thực tế template.docx sang PDF")
    void testActualTemplateDocxToPdf() throws Exception {
        java.io.File file = new java.io.File("C:\\Users\\baoth\\.gemini\\antigravity\\brain\\a8d4c0b2-4a77-411a-9973-673b799ba62d\\scratch\\template.docx");
        if (!file.exists()) return;

        byte[] docxBytes = java.nio.file.Files.readAllBytes(file.toPath());
        Map<String, String> values = new HashMap<>();
        values.put("hom_nay", "20");
        values.put("thang _nay", "11");
        values.put("nam_nay", "2026");
        values.put("ten_nhan_vien", "Nguyễn Văn Bảo");
        values.put("ma_nv", "NV-001");
        values.put("khach_thue_ten", "Trần Thị Khách");
        values.put("gia_thue", "4,500,000");
        values.put("tien_coc", "4,500,000");

        DocumentData data = DocumentData.builder().values(values).build();
        VietnameseFontProvider fontProvider = new VietnameseFontProvider();
        DocumentGenerator generator = new DocumentGenerator(fontProvider);

        byte[] pdfBytes = generator.generate(docxBytes, "docx", data, "PDF");
        java.nio.file.Files.write(java.nio.file.Paths.get("C:\\Users\\baoth\\.gemini\\antigravity\\brain\\a8d4c0b2-4a77-411a-9973-673b799ba62d\\scratch\\actual_output.pdf"), pdfBytes);

        // Render trang ra PNG để kiểm tra độ sắc nét và căn chỉnh layout
        try (PDDocument pdfDoc = Loader.loadPDF(new RandomAccessReadBuffer(pdfBytes))) {
            org.apache.pdfbox.rendering.PDFRenderer renderer = new org.apache.pdfbox.rendering.PDFRenderer(pdfDoc);
            for (int i = 0; i < pdfDoc.getNumberOfPages(); i++) {
                java.awt.image.BufferedImage img = renderer.renderImageWithDPI(i, 150);
                javax.imageio.ImageIO.write(img, "PNG", new java.io.File("C:\\Users\\baoth\\.gemini\\antigravity\\brain\\a8d4c0b2-4a77-411a-9973-673b799ba62d\\scratch\\page_" + (i + 1) + ".png"));
            }
        }

        assertThat(pdfBytes).isNotEmpty();
    }
}
