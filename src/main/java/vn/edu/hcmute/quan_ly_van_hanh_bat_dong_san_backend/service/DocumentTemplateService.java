package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateTemplateInfoRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;

import java.util.List;
import java.util.UUID;

public interface DocumentTemplateService {

    List<DocumentTemplateResponse> listTemplates(UUID hostId, TemplateType type, Boolean active, String keyword);

    DocumentTemplateDetailResponse getTemplateDetail(UUID hostId, UUID templateId);

    DocumentTemplateDetailResponse uploadTemplate(UUID hostId,
                                                  MultipartFile file,
                                                  String name,
                                                  TemplateType type,
                                                  String description,
                                                  Boolean isDefault);

    TemplateVersionResponse replaceFileVersion(UUID hostId,
                                               UUID templateId,
                                               MultipartFile file,
                                               String changeNote);

    DocumentTemplateDetailResponse updateTemplateInfo(UUID hostId,
                                                      UUID templateId,
                                                      UpdateTemplateInfoRequest request);

    DocumentTemplateDetailResponse setDefaultTemplate(UUID hostId, UUID templateId);

    DocumentTemplateDetailResponse deactivateTemplate(UUID hostId, UUID templateId);

    DocumentTemplateDetailResponse activateTemplate(UUID hostId, UUID templateId);

    List<TemplateVariableResponse> getSupportedVariables(TemplateType type);

    ValidationResultResponse validateFile(MultipartFile file, TemplateType type);

    byte[] loadTemplateFileBytes(UUID hostId, UUID templateId, Integer versionNo);

    String getTemplateFilename(UUID hostId, UUID templateId, Integer versionNo);
}
