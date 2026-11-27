package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cash_attachment_staging")
@Getter
public class CashAttachmentStaging {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "host_id", nullable = false, updatable = false)
    private UUID hostId;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private long fileSize;

    @Column(name = "storage_key", nullable = false, length = 500)
    private String storageKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CashAttachmentStaging() {}

    public static CashAttachmentStaging create(UUID hostId, String fileName, String contentType,
                                               long fileSize, String storageKey, Instant createdAt) {
        var staged = new CashAttachmentStaging();
        staged.id = UUID.randomUUID();
        staged.hostId = hostId;
        staged.fileName = fileName;
        staged.contentType = contentType;
        staged.fileSize = fileSize;
        staged.storageKey = storageKey;
        staged.createdAt = createdAt;
        return staged;
    }
}
