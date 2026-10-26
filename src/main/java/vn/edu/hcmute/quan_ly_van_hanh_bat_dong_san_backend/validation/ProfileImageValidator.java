package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.ProfileStorageProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ProfileFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ValidatedProfileImage;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.*;
import java.util.*;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.IMAGE_FAILURE;

@Component
@RequiredArgsConstructor
public class ProfileImageValidator {
    private final ProfileStorageProperties properties;

    public ValidatedProfileImage validate(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > properties.maxBytes()) throw invalid();
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0 || bytes.length > properties.maxBytes()) throw invalid();
            return inspect(bytes);
        } catch (IOException | RuntimeException error) { throw invalid(); }
    }

    private ValidatedProfileImage inspect(byte[] bytes) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid();
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toUpperCase(Locale.ROOT);
                if (!properties.allowedFormats().contains(format)) throw invalid();
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > properties.maxPixels() || reader.read(0) == null) throw invalid();
                return new ValidatedProfileImage(bytes, format.equals("PNG") ? "image/png" : "image/jpeg", format.equals("PNG") ? "png" : "jpg");
            } finally { reader.dispose(); }
        }
    }
    private ProfileFailure invalid() { return new ProfileFailure(BAD_REQUEST, IMAGE_FAILURE, Map.of("logo", IMAGE_FAILURE)); }
}
