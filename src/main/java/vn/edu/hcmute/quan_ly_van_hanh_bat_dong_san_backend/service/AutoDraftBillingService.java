package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutoDraftJobRun;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface AutoDraftBillingService {
    record JobRunResponse(
            UUID id,
            LocalDate runDate,
            Instant startedAt,
            Instant finishedAt,
            AutoDraftJobRun.Status status,
            int totalHostsScanned,
            int totalContractsScanned,
            int createdCount,
            int waitingMeterCount,
            int errorCount,
            int expiredCount,
            Map<String, Object> details
    ) {}

    record JobLogPage(List<JobRunResponse> items, int page, boolean hasNext) {}

    JobRunResponse executeScheduledRun(LocalDate runDate);

    JobRunResponse triggerManualRun(LocalDate runDate);

    JobLogPage getJobLogs(int page);
}
