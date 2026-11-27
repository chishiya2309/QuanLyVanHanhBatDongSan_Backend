package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cash_entry_attachments")
@Getter
public class CashEntryAttachment {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "host_id", nullable = false, updatable = false)
    private UUID hostId;

    @Column(name = "entry_id", nullable = false, updatable = false)
    private UUID entryId;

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

    protected CashEntryAttachment() {}

    public static CashEntryAttachment create(UUID hostId, UUID entryId, String fileName,
                                             String contentType, long fileSize,
                                             String storageKey, Instant createdAt) {
        var attachment = new CashEntryAttachment();
        attachment.id = UUID.randomUUID();
        attachment.hostId = hostId;
        attachment.entryId = entryId;
        attachment.fileName = fileName;
        attachment.contentType = contentType;
        attachment.fileSize = fileSize;
        attachment.storageKey = storageKey;
        attachment.createdAt = createdAt;
        return attachment;
    }
}
