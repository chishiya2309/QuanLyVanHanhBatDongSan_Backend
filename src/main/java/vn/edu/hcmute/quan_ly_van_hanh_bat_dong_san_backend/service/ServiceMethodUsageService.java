package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.UUID;

/** Future usage/invoice writers MUST call within their transaction before persisting first usage. No REST route. */
public interface ServiceMethodUsageService { void markUsed(UUID serviceId); }
