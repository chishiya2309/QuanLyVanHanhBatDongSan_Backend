package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogSystemCode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CatalogServiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CatalogProvisioningService;
import java.time.Clock;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class CatalogProvisioningServiceImpl implements CatalogProvisioningService {
    private final CatalogServiceRepository services;
    private final EntityManager entityManager;
    private final Clock clock;

    @Override @Transactional(propagation = Propagation.MANDATORY)
    public void provisionDefaults(Host host) {
        // The Host lock serializes even the first call, when no catalog rows exist yet.
        Host owner = entityManager.find(Host.class, host.getId(), LockModeType.PESSIMISTIC_WRITE);
        if (owner == null) throw new IllegalArgumentException("Host required");
        var at = clock.instant().truncatedTo(ChronoUnit.MICROS);
        for (var code : CatalogSystemCode.values())
            if (!services.existsByHostIdAndSystemCode(owner.getId(), code))
                services.save(CatalogService.provision(owner, code, at));
        services.flush();
    }
}
