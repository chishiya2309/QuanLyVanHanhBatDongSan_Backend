package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutoDraftJobRun;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomTenancy;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AutoDraftJobRunRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BillingPeriodAutoDraftRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BillingPeriodAutoDraftRepository.ExistingPeriodInvoice;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.SchedulerLockRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutoDraftBillingService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationService.AutoDraftHostSummary;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService.BatchItem;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AutoDraftBillingServiceImpl implements AutoDraftBillingService {

    public static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String LOCK_NAME = "UC55_AUTO_DRAFT_BILLING";
    private static final Duration LOCK_TTL = Duration.ofMinutes(15);
    private static final int LOG_PAGE_SIZE = 20;

    private final SchedulerLockRepository schedulerLocks;
    private final AutoDraftJobRunRepository jobRuns;
    private final HostRepository hosts;
    private final RentalContractRepository contracts;
    private final BillingPeriodAutoDraftRepository periodRepo;
    private final InvoiceDraftService invoiceDraftService;
    private final HostNotificationService hostNotifications;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    @Override
    public JobRunResponse executeScheduledRun(LocalDate runDate) {
        LocalDate effectiveDate = runDate != null ? runDate : LocalDate.now(VIETNAM_ZONE);
        return executeRun(effectiveDate);
    }

    @Override
    public JobRunResponse triggerManualRun(LocalDate runDate) {
        LocalDate effectiveDate = runDate != null ? runDate : LocalDate.now(VIETNAM_ZONE);
        return executeRun(effectiveDate);
    }

    @Override
    @Transactional(readOnly = true)
    public JobLogPage getJobLogs(int page) {
        if (page < 0) {
            throw new BadRequestException("Trang không hợp lệ.");
        }
        Page<AutoDraftJobRun> result = jobRuns.findAllByOrderByStartedAtDesc(PageRequest.of(page, LOG_PAGE_SIZE));
        return new JobLogPage(
                result.getContent().stream().map(AutoDraftBillingServiceImpl::toResponse).toList(),
                page,
                result.hasNext()
        );
    }

    private JobRunResponse executeRun(LocalDate runDate) {
        String lockOwner = "node-" + UUID.randomUUID();
        Instant startInstant = clock.instant();
        if (!schedulerLocks.tryAcquire(LOCK_NAME, lockOwner, startInstant, startInstant.plus(LOCK_TTL))) {
            AutoDraftJobRun skipped = saveInNewTx(AutoDraftJobRun.skippedLocked(runDate, startInstant));
            return toResponse(skipped);
        }

        AutoDraftJobRun jobRun = saveInNewTx(AutoDraftJobRun.start(runDate, startInstant));
        try {
            List<Host> enabledHosts = hosts.findAllAutoDraftEnabledWithAccount();
            if (enabledHosts.isEmpty()) {
                jobRun.complete(clock.instant(), 0, 0, 0, 0, 0, 0, Map.of("message", "No hosts enabled auto-draft"));
                return toResponse(saveInNewTx(jobRun));
            }

            List<UUID> hostIds = enabledHosts.stream().map(Host::getId).toList();
            List<RentalContract> activeContracts = contracts.findActiveContractsByHostIds(hostIds, RentalStatus.ACTIVE);
            Map<UUID, List<RentalContract>> contractsByHost = activeContracts.stream()
                    .collect(Collectors.groupingBy(c -> c.getHost().getId()));

            List<UUID> allTenancyIds = activeContracts.stream()
                    .flatMap(c -> c.getTenancies().stream())
                    .map(RoomTenancy::getId)
                    .distinct()
                    .toList();
            Map<UUID, List<ExistingPeriodInvoice>> existingByTenancy =
                    periodRepo.findExistingPeriodsByTenancyIds(allTenancyIds);

            int totalCreated = 0;
            int totalWaitingMeter = 0;
            int totalErrors = 0;
            int totalExpired = 0;
            List<String> allWaitingRooms = new ArrayList<>();
            List<String> allErrorRooms = new ArrayList<>();
            List<String> allExpiredContracts = new ArrayList<>();

            TransactionTemplate segmentTx = new TransactionTemplate(transactionManager);
            segmentTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

            for (Host host : enabledHosts) {
                List<RentalContract> hostContracts = contractsByHost.getOrDefault(host.getId(), List.of());
                int hostCreated = 0;
                List<String> hostWaitingRooms = new ArrayList<>();
                List<String> hostErrorRooms = new ArrayList<>();
                List<String> hostExpiredContracts = new ArrayList<>();

                for (RentalContract contract : hostContracts) {
                    BillingCycleCalculator.CyclePlanResult plan = BillingCycleCalculator.planDueCycles(
                            contract.getStartDate(),
                            contract.getEndDate(),
                            contract.getCycleMonths(),
                            contract.getBillingAnchor(),
                            null,
                            contract.getTenancies(),
                            runDate
                    );

                    String contractLabel = contract.getContractNumber() != null
                            ? contract.getContractNumber()
                            : contract.getId().toString();

                    if (plan.invalidContractData()) {
                        totalErrors++;
                        String err = contractLabel + ": Dữ liệu chu kỳ hợp đồng không hợp lệ";
                        hostErrorRooms.add(err);
                        allErrorRooms.add(err);
                        continue;
                    }

                    for (BillingCycleCalculator.DueCycle dueCycle : plan.dueCycles()) {
                        for (BillingCycleCalculator.CycleSegment segment : dueCycle.segments()) {
                            List<ExistingPeriodInvoice> tenancyPeriods =
                                    existingByTenancy.getOrDefault(segment.tenancyId(), List.of());
                            boolean alreadyHasInvoice = tenancyPeriods.stream().anyMatch(p ->
                                    p.fromDate().equals(segment.fromDate())
                                            && p.toDate().equals(segment.toDate())
                                            && p.invoiceId() != null
                            );
                            if (alreadyHasInvoice) {
                                continue; // Luồng phụ 5a
                            }

                            String roomLabel = segment.roomName() != null
                                    ? segment.roomName()
                                    : String.valueOf(segment.roomId());

                            try {
                                BatchItem result = segmentTx.execute(status -> {
                                    UUID periodId = periodRepo.findOrCreateOpenPeriod(
                                            segment.tenancyId(),
                                            segment.fromDate(),
                                            segment.toDate(),
                                            dueCycle.cycleStart(),
                                            dueCycle.cycleEnd()
                                    );
                                    BatchItem created = invoiceDraftService.createForSystem(
                                            host.getId(),
                                            host.getAccount().getId(),
                                            periodId
                                    );
                                    if ("FAILED".equals(created.status())) {
                                        throw new IllegalStateException(created.message());
                                    }
                                    return created;
                                });

                                if (result != null && !"EXISTS".equals(result.status())) {
                                    hostCreated++;
                                    totalCreated++;
                                    if ("NEEDS_ATTENTION".equals(result.status())) {
                                        totalWaitingMeter++;
                                        hostWaitingRooms.add(roomLabel);
                                        allWaitingRooms.add(roomLabel);
                                    }
                                }
                            } catch (RuntimeException ex) {
                                // Ngoại lệ E7a: Cô lập lỗi theo từng phòng, transaction REQUIRES_NEW đã rollback
                                log.warn("Auto-draft failed for room {} (contract {}): {}",
                                        roomLabel, contractLabel, ex.getMessage());
                                totalErrors++;
                                String errMsg = roomLabel + " (" + ex.getMessage() + ")";
                                hostErrorRooms.add(errMsg);
                                allErrorRooms.add(errMsg);
                            }
                        }
                    }

                    if (plan.expiredReached()) {
                        totalExpired++;
                        hostExpiredContracts.add(contractLabel);
                        allExpiredContracts.add(contractLabel);
                    }
                }

                AutoDraftHostSummary summary = new AutoDraftHostSummary(
                        runDate,
                        hostCreated,
                        List.copyOf(hostWaitingRooms),
                        List.copyOf(hostErrorRooms),
                        List.copyOf(hostExpiredContracts)
                );
                // Luồng phụ 4a: Chỉ gửi 01 thông báo tổng kết khi có bản nháp mới hoặc cảnh báo
                hostNotifications.sendAutoDraftSummary(host.getId(), summary);
            }

            Map<String, Object> details = new LinkedHashMap<>();
            details.put("waitingMeterRooms", allWaitingRooms);
            details.put("errorRooms", allErrorRooms);
            details.put("expiredContracts", allExpiredContracts);

            jobRun.complete(
                    clock.instant(),
                    enabledHosts.size(),
                    activeContracts.size(),
                    totalCreated,
                    totalWaitingMeter,
                    totalErrors,
                    totalExpired,
                    details
            );
            return toResponse(saveInNewTx(jobRun));
        } catch (RuntimeException ex) {
            log.error("Auto-draft scheduled run failed unexpectedly", ex);
            jobRun.fail(clock.instant(), ex.getMessage());
            return toResponse(saveInNewTx(jobRun));
        } finally {
            schedulerLocks.release(LOCK_NAME, lockOwner);
        }
    }

    private AutoDraftJobRun saveInNewTx(AutoDraftJobRun run) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return tx.execute(status -> jobRuns.save(run));
    }

    private static JobRunResponse toResponse(AutoDraftJobRun run) {
        return new JobRunResponse(
                run.getId(),
                run.getRunDate(),
                run.getStartedAt(),
                run.getFinishedAt(),
                run.getStatus(),
                run.getTotalHostsScanned(),
                run.getTotalContractsScanned(),
                run.getCreatedCount(),
                run.getWaitingMeterCount(),
                run.getErrorCount(),
                run.getExpiredCount(),
                run.getDetails()
        );
    }
}
