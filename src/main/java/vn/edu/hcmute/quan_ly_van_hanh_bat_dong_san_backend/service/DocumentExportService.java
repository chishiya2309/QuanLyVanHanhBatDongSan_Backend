package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentExportOptionsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExportedDocumentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.ExportedDocument;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ExportCmd;

import java.util.List;
import java.util.UUID;

public interface DocumentExportService {

    DocumentExportOptionsResponse getExportOptions(TemplateType sourceType, UUID sourceId, UUID hostId);

    ExportedDocumentResponse export(ExportCmd cmd, UUID hostId);

    DocumentPreviewResponse preview(ExportCmd cmd, UUID hostId);

    List<ExportedDocumentResponse> getExportHistory(TemplateType sourceType, UUID sourceId, UUID hostId);

    byte[] downloadExportedDocument(UUID documentId, UUID hostId);

    ExportedDocument getExportedDocumentDetail(UUID documentId, UUID hostId);
}
