package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.AutoDraftBillingServiceImpl.VIETNAM_ZONE;

@Component
@ConditionalOnProperty(value = "app.auto-draft.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class AutoDraftBillingScheduler {

    private final AutoDraftBillingService autoDraftBillingService;
    private final Clock clock;

    @Scheduled(cron = "${app.auto-draft.cron:0 0 1 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void runDailyAutoDraft() {
        LocalDate runDate = LocalDate.now(clock.withZone(VIETNAM_ZONE));
        log.info("Starting UC55 daily auto-draft billing job for date {}", runDate);
        autoDraftBillingService.executeScheduledRun(runDate);
    }
}
