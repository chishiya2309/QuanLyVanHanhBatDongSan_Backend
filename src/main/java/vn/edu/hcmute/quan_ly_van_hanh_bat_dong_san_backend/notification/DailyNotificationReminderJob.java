package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.NotificationServiceImpl;

import java.time.Clock;
import java.time.LocalDate;

@Component
@ConditionalOnProperty(name = "app.notifications.daily-reminder.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class DailyNotificationReminderJob {
    private final NotificationService notificationService;
    private final Clock clock;

    @Scheduled(cron = "${app.notifications.daily-reminder-cron:0 0 8 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void runDailyPaymentReminders() {
        LocalDate referenceDate = LocalDate.now(clock.withZone(NotificationServiceImpl.VN_ZONE));
        try {
            notificationService.schedulePaymentReminders(referenceDate);
        } catch (RuntimeException ex) {
            log.error("DailyNotificationReminderJob (UC62) failed for date {}", referenceDate, ex);
        }
        try {
            notificationService.scheduleContractExpiryReminders(referenceDate);
        } catch (RuntimeException ex) {
            log.error("DailyNotificationReminderJob (UC64) failed for date {}", referenceDate, ex);
        }
        try {
            notificationService.scheduleBillingDueReminders(referenceDate);
        } catch (RuntimeException ex) {
            log.error("DailyNotificationReminderJob (UC65) failed for date {}", referenceDate, ex);
        }
    }
}
