package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentExportAuditLog;

import java.util.List;
import java.util.UUID;

public interface DocumentExportAuditLogRepository extends JpaRepository<DocumentExportAuditLog, UUID> {
    List<DocumentExportAuditLog> findByInvoiceIdOrderByCreatedAtDesc(UUID invoiceId);
}
