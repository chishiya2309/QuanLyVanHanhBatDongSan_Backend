package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

@Slf4j
@Service
public class FileStorageService {

    @Value("${app.storage.upload-dir:./uploads}")
    private String baseUploadDir;

    @Value("${app.storage.base-url:/api/v1/document-templates/files}")
    private String baseUrl;

    @PostConstruct
    public void init() {
        try {
            Path path = Paths.get(baseUploadDir).toAbsolutePath().normalize();
            if (!Files.exists(path)) {
                Files.createDirectories(path);
            }
        } catch (IOException e) {
            log.error("Không thể khởi tạo thư mục lưu trữ file: {}", e.getMessage(), e);
        }
    }

    public StoredFile store(byte[] bytes, String originalFilename, String subDir) {
        if (bytes == null || bytes.length == 0) {
            throw new RuntimeException("Không có dữ liệu file để lưu trữ");
        }

        try {
            String sanitizedFilename = (originalFilename != null)
                    ? Paths.get(originalFilename).getFileName().toString()
                    : "document";

            String extension = "";
            int dotIndex = sanitizedFilename.lastIndexOf('.');
            if (dotIndex >= 0) {
                extension = sanitizedFilename.substring(dotIndex);
            }

            String fileKey = subDir + "/" + UUID.randomUUID() + extension;
            Path targetPath = Paths.get(baseUploadDir, fileKey).toAbsolutePath().normalize();

            if (targetPath.getParent() != null && !Files.exists(targetPath.getParent())) {
                Files.createDirectories(targetPath.getParent());
            }

            Files.write(targetPath, bytes, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

            String fileUrl = baseUrl + "/" + fileKey;

            return new StoredFile(
                    fileUrl,
                    fileKey,
                    sanitizedFilename,
                    (long) bytes.length
            );
        } catch (IOException e) {
            log.error("Lỗi khi ghi file lưu trữ: {}", e.getMessage(), e);
            throw new RuntimeException("Lỗi lưu trữ tệp tin");
        }
    }

    public byte[] readBytes(String fileKey) {
        try {
            Path basePath = Paths.get(baseUploadDir).toAbsolutePath().normalize();
            Path targetPath = basePath.resolve(fileKey).normalize();
            if (!targetPath.startsWith(basePath)) {
                throw new SecurityException("Đường dẫn tệp không hợp lệ: " + fileKey);
            }
            if (!Files.exists(targetPath)) {
                throw new RuntimeException("Không tìm thấy tệp trong kho lưu trữ: " + fileKey);
            }
            return Files.readAllBytes(targetPath);
        } catch (IOException e) {
            log.error("Lỗi khi đọc file {}: {}", fileKey, e.getMessage(), e);
            throw new RuntimeException("Lỗi đọc tệp tin");
        }
    }

    public void deleteIfExists(String fileKey) {
        if (fileKey == null || fileKey.isBlank()) {
            return;
        }
        try {
            Path basePath = Paths.get(baseUploadDir).toAbsolutePath().normalize();
            Path targetPath = basePath.resolve(fileKey).normalize();
            if (!targetPath.startsWith(basePath)) {
                log.warn("Bỏ qua xóa tệp ngoài thư mục lưu trữ: {}", fileKey);
                return;
            }
            Files.deleteIfExists(targetPath);
        } catch (IOException e) {
            log.warn("Không thể xóa tệp tạm {}: {}", fileKey, e.getMessage());
        }
    }

    public record StoredFile(
            String fileUrl,
            String fileKey,
            String originalFilename,
            Long fileSize
    ) {}
}
