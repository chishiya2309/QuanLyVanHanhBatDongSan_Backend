package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AssetFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.AssetSearchQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.AssetServiceImpl;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AssetServiceAuthorizationTest {
    private final AssetRepository assets = mock(AssetRepository.class);
    private final AssetConditionRecordRepository records = mock(AssetConditionRecordRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final AssetPlacementRepository placements = mock(AssetPlacementRepository.class);
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final AssetServiceImpl service = new AssetServiceImpl(assets, records, accounts, placements, rooms, Clock.systemUTC());

    @AfterEach void clearContext() { SecurityContextHolder.clearContext(); }

    @Test void everyServiceMethodRequiresAuthenticationBeforeAccessingResources() {
        assertDenied(HttpStatus.UNAUTHORIZED);
    }

    @ParameterizedTest @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void serviceDoesNotInheritBroadPermissionsFromTheGenericAuthorizationService(AccountRole role) {
        var principal = new Principal(UUID.randomUUID(), role, UUID.randomUUID(), UUID.randomUUID());
        var identity = new SessionIdentity(UUID.randomUUID(), principal, "actor");
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of()));
        assertDenied(HttpStatus.FORBIDDEN);
    }

    private void assertDenied(HttpStatus status) {
        List<Runnable> operations = List.of(
                () -> service.listAssets(new AssetSearchQuery(0, 20, null)),
                () -> service.getAsset(UUID.randomUUID()), () -> service.createAsset(null),
                () -> service.updateAsset(UUID.randomUUID(), null), () -> service.recordCondition(UUID.randomUUID(), null),
                () -> service.assignAsset(UUID.randomUUID(), null), () -> service.transferAsset(UUID.randomUUID(), null),
                () -> service.history(UUID.randomUUID()));
        for (Runnable operation : operations)
            assertEquals(status, assertThrows(AssetFailure.class, operation::run).getStatus());
        verifyNoInteractions(assets, records, accounts, placements, rooms);
    }
}
