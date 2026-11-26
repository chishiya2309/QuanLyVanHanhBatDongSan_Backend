package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "auto_draft_job_runs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AutoDraftJobRun {

    public enum Status {
        RUNNING,
        COMPLETED,
        SKIPPED_LOCKED,
        FAILED
    }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "run_date", nullable = false)
    private LocalDate runDate;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private Status status;

    @Column(name = "total_hosts_scanned", nullable = false)
    private int totalHostsScanned;

    @Column(name = "total_contracts_scanned", nullable = false)
    private int totalContractsScanned;

    @Column(name = "created_count", nullable = false)
    private int createdCount;

    @Column(name = "waiting_meter_count", nullable = false)
    private int waitingMeterCount;

    @Column(name = "error_count", nullable = false)
    private int errorCount;

    @Column(name = "expired_count", nullable = false)
    private int expiredCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details", nullable = false)
    private Map<String, Object> details = new LinkedHashMap<>();

    public static AutoDraftJobRun start(LocalDate runDate, Instant startedAt) {
        AutoDraftJobRun run = new AutoDraftJobRun();
        run.id = UUID.randomUUID();
        run.runDate = runDate;
        run.startedAt = startedAt;
        run.status = Status.RUNNING;
        run.details = new LinkedHashMap<>();
        return run;
    }

    public static AutoDraftJobRun skippedLocked(LocalDate runDate, Instant now) {
        AutoDraftJobRun run = start(runDate, now);
        run.finishedAt = now;
        run.status = Status.SKIPPED_LOCKED;
        run.details = Map.of("reason", "Another node is currently holding the auto-draft billing lock.");
        return run;
    }

    public void complete(
            Instant finishedAt,
            int totalHostsScanned,
            int totalContractsScanned,
            int createdCount,
            int waitingMeterCount,
            int errorCount,
            int expiredCount,
            Map<String, Object> details
    ) {
        this.finishedAt = finishedAt;
        this.status = Status.COMPLETED;
        this.totalHostsScanned = totalHostsScanned;
        this.totalContractsScanned = totalContractsScanned;
        this.createdCount = createdCount;
        this.waitingMeterCount = waitingMeterCount;
        this.errorCount = errorCount;
        this.expiredCount = expiredCount;
        this.details = details == null ? Map.of() : new LinkedHashMap<>(details);
    }

    public void fail(Instant finishedAt, String errorMessage) {
        this.finishedAt = finishedAt;
        this.status = Status.FAILED;
        this.details = Map.of("error", errorMessage == null ? "Unknown error" : errorMessage);
    }
}
