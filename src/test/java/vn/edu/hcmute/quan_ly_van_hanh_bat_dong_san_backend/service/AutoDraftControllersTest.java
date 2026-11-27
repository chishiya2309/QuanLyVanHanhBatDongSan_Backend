package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.AutoDraftJobController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.HostAutoDraftSettingsController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.HostAutoDraftSettingsController.UpdateAutoDraftRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.HostNotificationController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutoDraftJobRun;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotification;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationService.AutoDraftHostSummary;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.HostAutoDraftSettingsServiceImpl;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.HostNotificationServiceImpl;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AutoDraftControllersTest {

    private static final Instant NOW = Instant.parse("2026-02-01T01:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void hostSettingsControllerGetsAndUpdatesAutoDraftFlag() {
        HostRepository hostRepo = mock(HostRepository.class);
        var service = new HostAutoDraftSettingsServiceImpl(new AuthorizationService(), hostRepo, FIXED_CLOCK);
        var controller = new HostAutoDraftSettingsController(service);

        UUID hostId = UUID.randomUUID();
        SessionIdentity identity = new SessionIdentity(
                UUID.randomUUID(),
                new Principal(UUID.randomUUID(), AccountRole.HOST, hostId, null),
                "host"
        );
        Host host = mock(Host.class);
        when(host.isAutoDraftEnabled()).thenReturn(true);
        when(host.getAutoDraftUpdatedAt()).thenReturn(NOW);
        when(hostRepo.findById(hostId)).thenReturn(Optional.of(host));
        when(hostRepo.updateAutoDraftEnabled(hostId, true, NOW)).thenReturn(1);

        var getRes = controller.get(identity);
        assertEquals(200, getRes.getStatus());
        assertTrue(getRes.getData().autoDraftEnabled());

        var putRes = controller.update(identity, new UpdateAutoDraftRequest(true));
        assertEquals(200, putRes.getStatus());
        assertTrue(putRes.getData().autoDraftEnabled());
        verify(hostRepo).updateAutoDraftEnabled(hostId, true, NOW);
    }

    @Test
    void hostNotificationControllerListsInboxAndDeduplicatesDailySummary() {
        HostNotificationRepository repo = mock(HostNotificationRepository.class);
        var service = new HostNotificationServiceImpl(repo, new AuthorizationService(), FIXED_CLOCK);
        var controller = new HostNotificationController(service);

        UUID hostId = UUID.randomUUID();
        SessionIdentity identity = new SessionIdentity(
                UUID.randomUUID(),
                new Principal(UUID.randomUUID(), AccountRole.HOST, hostId, null),
                "host"
        );

        var summary = new AutoDraftHostSummary(
                LocalDate.of(2026, 2, 1), 3, List.of("P101"), List.of(), List.of()
        );
        when(repo.existsByHostIdAndTypeAndRunDateAndSummaryHash(eq(hostId), anyString(), any(), anyString()))
                .thenReturn(false)
                .thenReturn(true);

        service.sendAutoDraftSummary(hostId, summary);
        service.sendAutoDraftSummary(hostId, summary);
        verify(repo, times(1)).save(any(HostNotification.class));

        HostNotification saved = HostNotification.autoDraftSummary(
                hostId, LocalDate.of(2026, 2, 1), "Title", "Body", Map.of(), "hash", NOW
        );
        when(repo.findAllByHostIdOrderByCreatedAtDescIdDesc(eq(hostId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(saved)));
        when(repo.markAsRead(saved.getId(), hostId)).thenReturn(1);

        var inboxRes = controller.inbox(identity, 0);
        assertEquals(200, inboxRes.getBody().getStatus());
        assertEquals(1, inboxRes.getBody().getData().items().size());

        var readRes = controller.markAsRead(identity, saved.getId());
        assertEquals(200, readRes.getStatus());
    }

    @Test
    void adminJobControllerTriggersAndFetchesLogs() {
        AutoDraftBillingService billingService = mock(AutoDraftBillingService.class);
        var controller = new AutoDraftJobController(billingService);

        LocalDate runDate = LocalDate.of(2026, 2, 1);
        var runRes = new AutoDraftBillingService.JobRunResponse(
                UUID.randomUUID(), runDate, NOW, NOW, AutoDraftJobRun.Status.COMPLETED,
                1, 5, 5, 0, 0, 0, Map.of()
        );
        when(billingService.triggerManualRun(runDate)).thenReturn(runRes);
        when(billingService.getJobLogs(0)).thenReturn(new AutoDraftBillingService.JobLogPage(List.of(runRes), 0, false));

        var triggerApi = controller.trigger(runDate);
        assertEquals(200, triggerApi.getStatus());
        assertEquals(5, triggerApi.getData().createdCount());

        var logsApi = controller.getLogs(0);
        assertEquals(200, logsApi.getStatus());
        assertEquals(1, logsApi.getData().items().size());
    }
}
