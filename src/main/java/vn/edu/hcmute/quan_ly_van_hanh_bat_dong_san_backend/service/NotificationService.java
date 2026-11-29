package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.time.LocalDate;

public interface NotificationService {
    record PaymentReminderSummary(
        LocalDate referenceDate,
        int scannedInvoices,
        int paymentDueCreated,
        int overdueCreated,
        int skippedDuplicate,
        int skippedNoContact
    ) {}

    PaymentReminderSummary schedulePaymentReminders(LocalDate referenceDate);
}
