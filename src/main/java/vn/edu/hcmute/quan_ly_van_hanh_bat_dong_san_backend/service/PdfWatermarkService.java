package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Service to stamp diagonal semi-transparent watermarks on PDF pages (UC79).
 */
@Slf4j
@Service
public class PdfWatermarkService {

    public byte[] addWatermark(byte[] pdfBytes, String watermarkText) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            return pdfBytes;
        }
        try (PDDocument doc = Loader.loadPDF(new RandomAccessReadBuffer(pdfBytes));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDFont font = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            float fontSize = 32f;

            PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
            gs.setNonStrokingAlphaConstant(0.20f); // 20% opacity

            for (PDPage page : doc.getPages()) {
                PDRectangle mediaBox = page.getMediaBox();
                float width = mediaBox.getWidth();
                float height = mediaBox.getHeight();
                float stringWidth = font.getStringWidth(watermarkText) / 1000 * fontSize;

                try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    cs.setGraphicsStateParameters(gs);
                    cs.setNonStrokingColor(160 / 255f, 160 / 255f, 160 / 255f);
                    cs.beginText();
                    cs.setFont(font, fontSize);

                    // Center rotation at 45 degrees
                    Matrix matrix = new Matrix();
                    matrix.translate(width / 2f, height / 2f);
                    matrix.rotate(Math.toRadians(45));
                    matrix.translate(-stringWidth / 2f, 0);

                    cs.setTextMatrix(matrix);
                    cs.showText(watermarkText);
                    cs.endText();
                }
            }

            doc.save(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi chèn watermark vào PDF: {}", e.getMessage(), e);
            return pdfBytes; // Return original if watermark stamping fails
        }
    }
}
