package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Service to stamp diagonal semi-transparent watermarks on PDF pages (UC53, UC79).
 */
@Slf4j
@Service
public class PdfWatermarkService {

    public byte[] addWatermark(byte[] pdfBytes, String watermarkText) {
        if (pdfBytes == null || pdfBytes.length == 0 || watermarkText == null || watermarkText.isBlank()) {
            return pdfBytes;
        }
        try (PDDocument doc = Loader.loadPDF(new RandomAccessReadBuffer(pdfBytes));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDFont font = loadWatermarkFont(doc);
            float baseFontSize = watermarkText.length() > 36 ? 20f : 32f;

            PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
            gs.setNonStrokingAlphaConstant(0.20f);

            for (PDPage page : doc.getPages()) {
                PDRectangle mediaBox = page.getMediaBox();
                float width = mediaBox.getWidth();
                float height = mediaBox.getHeight();
                float stringWidth = font.getStringWidth(watermarkText) / 1000 * baseFontSize;
                float fontSize = baseFontSize;
                float maxDiag = (float) Math.hypot(width, height) * 0.72f;
                if (stringWidth > maxDiag && stringWidth > 0) {
                    fontSize = baseFontSize * (maxDiag / stringWidth);
                    stringWidth = font.getStringWidth(watermarkText) / 1000 * fontSize;
                }

                try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    cs.setGraphicsStateParameters(gs);
                    cs.setNonStrokingColor(160 / 255f, 160 / 255f, 160 / 255f);
                    cs.beginText();
                    cs.setFont(font, fontSize);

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
        } catch (IOException e) {
            log.error("Failed to apply watermark to PDF: {}", e.getMessage(), e);
            return pdfBytes;
        }
    }

    private PDFont loadWatermarkFont(PDDocument doc) {
        try {
            ClassPathResource resource = new ClassPathResource("fonts/LiberationSans-Bold.ttf");
            if (resource.exists()) {
                try (InputStream is = resource.getInputStream()) {
                    return PDType0Font.load(doc, is, true);
                }
            }
        } catch (IOException e) {
            log.warn("Could not load LiberationSans-Bold.ttf for watermark, falling back to Helvetica", e);
        }
        return new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    }
}
