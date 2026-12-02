package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.ExportedDocument;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ExportedDocumentRepository extends JpaRepository<ExportedDocument, UUID> {

    Optional<ExportedDocument> findByIdAndHost_Id(UUID id, UUID hostId);

    @Query("SELECT COUNT(ed) > 0 FROM ExportedDocument ed WHERE ed.usedVersion.template.id = :templateId")
    boolean existsByTemplateId(@Param("templateId") UUID templateId);

    List<ExportedDocument> findByContractIdOrderByGeneratedAtDesc(UUID contractId);

    List<ExportedDocument> findByHandoverIdOrderByGeneratedAtDesc(UUID handoverId);

    List<ExportedDocument> findByInvoiceIdOrderByGeneratedAtDesc(UUID invoiceId);

    Optional<ExportedDocument> findFirstByInvoiceIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
            UUID invoiceId, UUID templateVersionId, String format);

    List<ExportedDocument> findByEntryIdOrderByGeneratedAtDesc(UUID entryId);

    Optional<ExportedDocument> findFirstByEntryIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
            UUID entryId, UUID templateVersionId, String format);
}

