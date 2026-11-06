package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.http.HttpStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import java.time.Instant;
import java.util.List;

/** Internal history operations; callers verify ownership and hold the aggregate lock on mutation. */
public interface PriceRevisionService {
    PriceRevision catalogCurrent(CatalogService owner, List<PriceRevision> history, Instant at, HttpStatus status, String message);
    PriceRevision current(List<PriceRevision> history, Instant initializedAt, Instant createdAt, Instant at, HttpStatus status, String message);
    PriceRevision reviseCatalog(CatalogService owner, PriceRevision previous, Money price, boolean prorate, Instant at, boolean activateFirst, String conflictMessage);
}
