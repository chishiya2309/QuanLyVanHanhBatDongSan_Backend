package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProrateMode;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "host_notification_settings")
@Getter
@Setter
public class HostNotificationSettings {
    @Id
    @Column(name = "host_id", nullable = false, updatable = false)
    private UUID hostId;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled = true;

    @Column(name = "new_invoice_notification_enabled", nullable = false)
    private boolean newInvoiceNotificationEnabled = true;

    @Column(name = "payment_reminder_enabled", nullable = false)
    private boolean paymentReminderEnabled = true;

    @Column(name = "payment_reminder_days", nullable = false)
    private int paymentReminderDays = 3;

    @Column(name = "overdue_alert_enabled", nullable = false)
    private boolean overdueAlertEnabled = true;

    @Column(name = "contract_reminder_enabled", nullable = false)
    private boolean contractReminderEnabled = true;

    @Column(name = "contract_reminder_days", nullable = false, length = 100)
    private String contractReminderDays = "30,15,7";

    @Column(name = "billing_reminder_enabled", nullable = false)
    private boolean billingReminderEnabled = true;

    @Column(name = "invoice_due_days", nullable = false)
    private int invoiceDueDays = 5;

    @Enumerated(EnumType.STRING)
    @Column(name = "prorate_mode", nullable = false, length = 30)
    private ProrateMode prorateMode = ProrateMode.ACTUAL_MONTH_DAYS;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected HostNotificationSettings() {}

    public static HostNotificationSettings defaults(UUID hostId) {
        var settings = new HostNotificationSettings();
        settings.hostId = hostId;
        settings.updatedAt = Instant.now();
        return settings;
    }
}
