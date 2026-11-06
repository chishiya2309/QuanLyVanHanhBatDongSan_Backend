package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.CatalogHostAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ServiceMethodUsageService;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service @RequiredArgsConstructor
public class ServiceMethodUsageServiceImpl implements ServiceMethodUsageService {
    private final AccountRepository accounts;
    private final CatalogServiceRepository services;
    private final Clock clock;
    @Override @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void markUsed(UUID serviceId) {
        UUID hostId = CatalogHostAccess.requireHost(accounts).getId();
        if (serviceId == null) throw CatalogFailure.validation(Map.of("serviceId", CatalogMessages.INVALID_DATA));
        var owner = services.lockByIdAndHostId(serviceId, hostId)
                .orElseThrow(() -> new CatalogFailure(HttpStatus.NOT_FOUND, CatalogMessages.NOT_FOUND));
        if (owner.getMethodLockedAt() != null) return;
        var at = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (at.isBefore(owner.getUpdatedAt())) throw new CatalogFailure(HttpStatus.CONFLICT, PolicyMessages.TIME_CONFLICT);
        owner.markUsed(at);
        owner.changedAt(at);
        services.flush();
    }
}
