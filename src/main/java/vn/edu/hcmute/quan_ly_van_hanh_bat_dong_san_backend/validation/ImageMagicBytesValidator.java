package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation;

import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class ImageMagicBytesValidator {

    public static final long MAX_PROOF_BYTES = 10L * 1024L * 1024L;
    public static final String INVALID_FILE_MESSAGE =
            "Vui lòng chọn tệp ảnh (JPG, PNG, WEBP) có dung lượng tối đa 10MB";

    private ImageMagicBytesValidator() {}

    public record ValidatedReceiptImage(byte[] bytes, String extension, String contentType, String sha256) {}

    public static ValidatedReceiptImage validate(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_PROOF_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_FILE_MESSAGE);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_FILE_MESSAGE);
        }
        if (bytes.length == 0 || bytes.length > MAX_PROOF_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_FILE_MESSAGE);
        }

        ImageFormat format = detectFormat(bytes);
        if (format == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_FILE_MESSAGE);
        }
        return new ValidatedReceiptImage(bytes, format.extension, format.contentType, sha256Hex(bytes));
    }

    public static ImageFormat detectFormat(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return ImageFormat.JPEG;
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return ImageFormat.PNG;
        }
        // WEBP: "RIFF" .... "WEBP"
        String riff = new String(bytes, 0, 4, StandardCharsets.US_ASCII);
        String webp = new String(bytes, 8, 4, StandardCharsets.US_ASCII);
        if ("RIFF".equals(riff) && "WEBP".equals(webp)) {
            return ImageFormat.WEBP;
        }
        return null;
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    public enum ImageFormat {
        JPEG("jpg", "image/jpeg"),
        PNG("png", "image/png"),
        WEBP("webp", "image/webp");

        final String extension;
        final String contentType;

        ImageFormat(String extension, String contentType) {
            this.extension = extension;
            this.contentType = contentType;
        }
    }
}
