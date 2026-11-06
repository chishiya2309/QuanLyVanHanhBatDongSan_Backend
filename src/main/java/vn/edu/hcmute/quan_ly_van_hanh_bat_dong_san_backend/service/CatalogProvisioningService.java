package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;

/** Internal Host lifecycle operation. Not exposed by a controller. Caller owns the transaction. */
public interface CatalogProvisioningService { void provisionDefaults(Host host); }
