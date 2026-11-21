package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentData;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;

import java.util.UUID;

/**
 * Strategy pattern interface for extracting business domain data into DocumentData.
 * Implemented per document type (Contracts, Handovers, Invoices, Cash Entries).
 */
public interface DocumentDataExtractor {

    boolean supports(TemplateType type);

    DocumentData extract(UUID sourceId, UUID hostId);
}
