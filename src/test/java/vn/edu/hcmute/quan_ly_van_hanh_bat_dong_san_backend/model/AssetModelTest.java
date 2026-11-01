package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import java.math.BigDecimal;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class AssetModelTest {
    @Test void exactVndAmountNeverRoundsOrExpandsAnOutOfRangeExponent() {
        for (String invalid : java.util.List.of("-1", "0.1", "99999999999999999999", "1e1000000", "1e-1000000"))
            assertThrows(IllegalArgumentException.class, () -> new Money(new BigDecimal(invalid)));
        assertEquals(new BigDecimal("100"), new Money(new BigDecimal("100.00")).amount());
        assertEquals(BigDecimal.ZERO, new Money(BigDecimal.ZERO).amount());
        assertEquals("VND", new Money(BigDecimal.ONE).currency().getCurrencyCode());
    }

    @Test void generalUpdatesAndInspectionNotesRemainIndependent() {
        Host host = ModelFixtures.host("asset-owner");
        var now = Instant.parse("2026-11-01T00:00:00Z");
        var asset = new Asset(host, "Bed", new Money(BigDecimal.TEN), now);
        var initial = asset.recordCondition(AssetState.GOOD, null, host.getAccount(), now);
        asset.update("Bed revised", new Money(BigDecimal.ONE), "general", now.plusSeconds(1));
        var inspected = asset.recordCondition(AssetState.DAMAGED, "inspection", host.getAccount(), now.plusSeconds(2));
        assertEquals(AssetState.GOOD, initial.getCondition());
        assertEquals(AssetState.DAMAGED, asset.getCondition());
        assertEquals("general", asset.getNote());
        assertEquals("inspection", inspected.getNote());
        assertEquals("Bed revised", asset.getName());
        assertEquals(now, asset.getCreatedAt());
        assertEquals(now.plusSeconds(2), asset.getUpdatedAt());
    }
}
