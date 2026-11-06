package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PricingStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CatalogFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PriceRevisionRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PriceRevisionService;
import java.time.Instant;
import java.util.*;

@Service @RequiredArgsConstructor
public class PriceRevisionServiceImpl implements PriceRevisionService {
    private final PriceRevisionRepository revisions;
    @Override public PriceRevision catalogCurrent(CatalogService owner, List<PriceRevision> history, Instant at, HttpStatus status, String message) {
        if (owner.getPricingStatus() == PricingStatus.UNCONFIGURED) {
            if (owner.getSystemCode() == null || owner.isActive() || owner.getPriceInitializedAt() != null || !history.isEmpty())
                throw new CatalogFailure(status, message);
            return null;
        }
        for (var price : history) if (price.getUnitPrice() == null || price.getProrate() == null) throw new CatalogFailure(status, message);
        return current(history, owner.getPriceInitializedAt(), owner.getCreatedAt(), at, status, message);
    }
    @Override public PriceRevision current(List<PriceRevision> history, Instant initializedAt, Instant createdAt, Instant at, HttpStatus status, String message) {
        if (history.isEmpty() || initializedAt == null || !initializedAt.equals(history.getFirst().getEffectiveFrom()))
            throw new CatalogFailure(status, message);
        PriceRevision previous = null;
        for (var price : history) {
            if (price.getEffectiveFrom().isBefore(createdAt) || price.getEffectiveFrom().isAfter(at)
                    || (price.getEffectiveTo() != null && !price.getEffectiveTo().isAfter(price.getEffectiveFrom()))
                    || (previous != null && !Objects.equals(previous.getEffectiveTo(), price.getEffectiveFrom())))
                throw new CatalogFailure(status, message);
            previous = price;
        }
        if (previous.getEffectiveTo() != null || !previous.effectiveAt(at)) throw new CatalogFailure(status, message);
        return previous;
    }
    @Override @Transactional(propagation = Propagation.MANDATORY)
    public PriceRevision reviseCatalog(CatalogService owner, PriceRevision previous, Money price, boolean prorate,
            Instant at, boolean activateFirst, String conflictMessage) {
        if (at.isBefore(owner.getUpdatedAt())) throw new CatalogFailure(HttpStatus.CONFLICT, conflictMessage);
        if (previous != null && previous.getUnitPrice().equals(price) && previous.isProrate() == prorate) return previous;
        if (previous == null) owner.initializePrice(at, activateFirst);
        else {
            if (!at.isAfter(previous.getEffectiveFrom())) throw new CatalogFailure(HttpStatus.CONFLICT, conflictMessage);
            previous.end(at);
            revisions.flush();
        }
        return revisions.save(new PriceRevision(owner, price, at, prorate, previous == null || previous.isEnabled()));
    }
}
