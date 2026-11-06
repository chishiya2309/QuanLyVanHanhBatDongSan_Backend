package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ResolvedServiceTerms;
import java.time.Instant;
import java.util.UUID;

public interface ServiceTermsResolver { ResolvedServiceTerms resolveAt(UUID roomServiceConfigId, Instant basisAt); }
