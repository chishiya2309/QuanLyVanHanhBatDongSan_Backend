package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.uc45;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.ImageMagicBytesValidator;

import static org.junit.jupiter.api.Assertions.*;

class ImageMagicBytesValidatorTest {

    @Test
    void acceptsValidJpegPngWebp() {
        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 1, 2, 3, 4, 5, 6, 7, 8};
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
        byte[] webp = new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};

        var jRes = ImageMagicBytesValidator.validate(new MockMultipartFile("file", "a.jpg", "image/jpeg", jpeg));
        assertEquals("jpg", jRes.extension());
        assertEquals("image/jpeg", jRes.contentType());
        assertEquals(64, jRes.sha256().length());

        var pRes = ImageMagicBytesValidator.validate(new MockMultipartFile("file", "a.png", "image/png", png));
        assertEquals("png", pRes.extension());

        var wRes = ImageMagicBytesValidator.validate(new MockMultipartFile("file", "a.webp", "image/webp", webp));
        assertEquals("webp", wRes.extension());
    }

    @Test
    void rejectsSpoofedExtensionOrOversizedFile() {
        byte[] spoofedPdf = "%PDF-1.4 fake image content".getBytes();
        MockMultipartFile spoofed = new MockMultipartFile("file", "fake.jpg", "image/jpeg", spoofedPdf);
        ResponseStatusException ex1 = assertThrows(ResponseStatusException.class,
                () -> ImageMagicBytesValidator.validate(spoofed));
        assertEquals(400, ex1.getStatusCode().value());

        byte[] oversized = new byte[(int) ImageMagicBytesValidator.MAX_PROOF_BYTES + 1];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;
        MockMultipartFile big = new MockMultipartFile("file", "big.jpg", "image/jpeg", oversized);
        ResponseStatusException ex2 = assertThrows(ResponseStatusException.class,
                () -> ImageMagicBytesValidator.validate(big));
        assertEquals(400, ex2.getStatusCode().value());
    }
}
