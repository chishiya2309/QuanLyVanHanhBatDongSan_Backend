package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import com.lowagie.text.Font;
import com.lowagie.text.pdf.BaseFont;
import fr.opensagres.xdocreport.itext.extension.font.IFontProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.File;
import java.io.InputStream;

/**
 * Dedicated FontProvider ensuring full Vietnamese Unicode rendering (UC78, UC79).
 * Preloads TrueType fonts with Identity-H encoding and embedded subsets.
 */
@Slf4j
@Component
public class VietnameseFontProvider implements IFontProvider {

    private static final String IDENTITY_H = BaseFont.IDENTITY_H;

    private BaseFont serifRegular;
    private BaseFont serifBold;
    private BaseFont serifItalic;
    private BaseFont serifBoldItalic;

    private BaseFont sansRegular;
    private BaseFont sansBold;
    private BaseFont sansItalic;
    private BaseFont sansBoldItalic;

    private BaseFont monoRegular;
    private BaseFont monoBold;

    public VietnameseFontProvider() {
        initFonts();
    }

    private void initFonts() {
        serifRegular = loadFont("fonts/LiberationSerif-Regular.ttf", "LiberationSerif-Regular");
        serifBold = loadFont("fonts/LiberationSerif-Bold.ttf", "LiberationSerif-Bold");
        serifItalic = loadFont("fonts/LiberationSerif-Italic.ttf", "LiberationSerif-Italic");
        serifBoldItalic = loadFont("fonts/LiberationSerif-BoldItalic.ttf", "LiberationSerif-BoldItalic");

        sansRegular = loadFont("fonts/LiberationSans-Regular.ttf", "LiberationSans-Regular");
        sansBold = loadFont("fonts/LiberationSans-Bold.ttf", "LiberationSans-Bold");
        sansItalic = loadFont("fonts/LiberationSans-Italic.ttf", "LiberationSans-Italic");
        sansBoldItalic = loadFont("fonts/LiberationSans-BoldItalic.ttf", "LiberationSans-BoldItalic");

        monoRegular = loadFont("fonts/LiberationMono-Regular.ttf", "LiberationMono-Regular");
        monoBold = loadFont("fonts/LiberationMono-Bold.ttf", "LiberationMono-Bold");

        log.info("VietnameseFontProvider initialized. SerifRegular loaded: {}, SansRegular loaded: {}",
                serifRegular != null, sansRegular != null);
    }

    private BaseFont loadFont(String resourcePath, String fontName) {
        // 1. Try classpath resource (bundled in JAR)
        try {
            ClassPathResource res = new ClassPathResource(resourcePath);
            if (res.exists()) {
                try (InputStream is = res.getInputStream()) {
                    byte[] bytes = is.readAllBytes();
                    return BaseFont.createFont(fontName + ".ttf", IDENTITY_H, BaseFont.EMBEDDED, true, bytes, null);
                }
            }
        } catch (Exception e) {
            log.warn("Không thể tải font từ resource classpath {}: {}", resourcePath, e.getMessage());
        }

        // 2. Try Linux container font paths
        String[] linuxPaths = new String[]{
                "/usr/share/fonts/truetype/liberation/" + fontName + ".ttf",
                "/usr/share/fonts/truetype/dejavu/DejaVuSerif.ttf",
                "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
        };
        for (String p : linuxPaths) {
            File f = new File(p);
            if (f.exists()) {
                try {
                    return BaseFont.createFont(p, IDENTITY_H, BaseFont.EMBEDDED);
                } catch (Exception ignored) {
                }
            }
        }

        // 3. Try Windows font paths
        String[] winPaths = new String[]{
                "C:/Windows/Fonts/times.ttf",
                "C:/Windows/Fonts/arial.ttf"
        };
        for (String p : winPaths) {
            File f = new File(p);
            if (f.exists()) {
                try {
                    return BaseFont.createFont(p, IDENTITY_H, BaseFont.EMBEDDED);
                } catch (Exception ignored) {
                }
            }
        }

        log.error("CẢNH BÁO: Không tìm thấy font TrueType cho {}", fontName);
        return null;
    }

    @Override
    public Font getFont(String familyName, String encoding, float size, int style, Color color) {
        // Sanitize undefined/negative style to NORMAL so bitwise flags don't trigger accidental strikethrough/underline
        if (style == Font.UNDEFINED || style < 0) {
            style = Font.NORMAL;
        }

        String lower = familyName != null ? familyName.toLowerCase() : "";

        boolean isBold = (style & Font.BOLD) != 0;
        boolean isItalic = (style & Font.ITALIC) != 0;

        BaseFont bf = selectBaseFont(lower, isBold, isItalic);
        if (bf != null) {
            // CRITICAL: Clean simulated bold/italic flags to prevent double-bolding distortion ("lỏ"),
            // since the selected TrueType BaseFont is already the native bold/italic font glyph!
            int cleanStyle = style;
            if (bf == serifBold || bf == sansBold || bf == monoBold ||
                bf == serifBoldItalic || bf == sansBoldItalic) {
                cleanStyle = cleanStyle & ~Font.BOLD;
            }
            if (bf == serifItalic || bf == sansItalic ||
                bf == serifBoldItalic || bf == sansBoldItalic) {
                cleanStyle = cleanStyle & ~Font.ITALIC;
            }
            return new Font(bf, size, cleanStyle, color != null ? color : Color.BLACK);
        }

        return com.lowagie.text.FontFactory.getFont(familyName, IDENTITY_H, true, size, style, color);
    }

    private BaseFont selectBaseFont(String lower, boolean isBold, boolean isItalic) {
        // Monospace
        if (lower.contains("mono") || lower.contains("courier") || lower.contains("consolas")) {
            if (isBold && monoBold != null) return monoBold;
            if (monoRegular != null) return monoRegular;
        }

        // Explicit Serif (Times New Roman, Georgia, Cambria, etc.)
        if (lower.contains("times") || lower.contains("serif") || lower.contains("roman")
                || lower.contains("cambria") || lower.contains("georgia")) {
            if (isBold && isItalic && serifBoldItalic != null) return serifBoldItalic;
            if (isBold && serifBold != null) return serifBold;
            if (isItalic && serifItalic != null) return serifItalic;
            if (serifRegular != null) return serifRegular;
        }

        // Modern Sans-serif (Aptos, Calibri, Arial, Tahoma, Helvetica, Verdana, Segoe UI, Roboto, and default)
        if (isBold && isItalic && sansBoldItalic != null) return sansBoldItalic;
        if (isBold && sansBold != null) return sansBold;
        if (isItalic && sansItalic != null) return sansItalic;
        if (sansRegular != null) return sansRegular;

        // Fallback to serif if sans wasn't loaded
        if (serifRegular != null) return serifRegular;
        return null;
    }
}
