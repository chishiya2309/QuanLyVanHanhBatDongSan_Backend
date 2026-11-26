package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UsageService {
    private final UsageAccess access;
    private final UsageRepository repo;
    private final UsageQueries queries;
    private final Clock clock;

    public UsageDtos.UsageContext getContext(UUID periodId) {
        if (periodId == null) {
            throw UsageFailure.invalid("periodId", "Vui lòng chọn kỳ tính phí hợp lệ");
        }
        return queries.getContext(periodId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public UsageDtos.SavedUsageResponse recordQuantity(UsageRequests.RecordQuantity request) {
        request.validate();
        var actor = access.require();

        var period = lockAndValidatePeriod(request.periodId(), actor.hostId());
        validateOptimisticVersion(request.periodId(), request.concurrencyVersion());

        var serviceInfo = repo.getServiceConfigInfo(request.roomServiceId())
            .orElseThrow(() -> UsageFailure.missing("Không tìm thấy cấu hình dịch vụ"));

        if (!Objects.equals(serviceInfo.hostId(), actor.hostId()) || !Objects.equals(serviceInfo.roomId(), period.roomId())) {
            throw UsageFailure.invalid("roomServiceId", "Dịch vụ không thuộc phòng hoặc nằm ngoài phạm vi quản lý");
        }

        if (!"QUANTITY".equalsIgnoreCase(serviceInfo.method())) {
            throw UsageFailure.conflict("INCOMPATIBLE_SERVICE_METHOD", "Dịch vụ không sử dụng phương pháp tính theo số lượng (QUANTITY)");
        }

        if (repo.hasServiceUsage(request.periodId(), request.roomServiceId())) {
            throw UsageFailure.conflict("SERVICE_USAGE_ALREADY_EXISTS", "Cặp kỳ–dịch vụ này đã được ghi nhận dữ liệu trước đó. Không cho phép ghi đè hoặc sửa trong chức năng này.");
        }

        UUID usageId = UUID.randomUUID();
        var now = clock.instant();
        repo.insertServiceUsage(usageId, request.periodId(), request.roomServiceId(), request.quantity(), null, actor.accountId(), now);

        return new UsageDtos.SavedUsageResponse(
            usageId,
            request.periodId(),
            request.roomServiceId(),
            serviceInfo.serviceName(),
            request.quantity(),
            null,
            now
        );
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public UsageDtos.SavedUsageResponse recordCustomFee(UsageRequests.RecordCustomFee request) {
        request.validate();
        var actor = access.require();

        var period = lockAndValidatePeriod(request.periodId(), actor.hostId());
        validateOptimisticVersion(request.periodId(), request.concurrencyVersion());

        var serviceInfo = repo.getServiceConfigInfo(request.roomServiceId())
            .orElseThrow(() -> UsageFailure.missing("Không tìm thấy cấu hình dịch vụ"));

        if (!Objects.equals(serviceInfo.hostId(), actor.hostId()) || !Objects.equals(serviceInfo.roomId(), period.roomId())) {
            throw UsageFailure.invalid("roomServiceId", "Dịch vụ không thuộc phòng hoặc nằm ngoài phạm vi quản lý");
        }

        if (!"CUSTOM".equalsIgnoreCase(serviceInfo.method())) {
            throw UsageFailure.conflict("INCOMPATIBLE_SERVICE_METHOD", "Dịch vụ không sử dụng phương pháp nhập khoản tiền thực tế (CUSTOM)");
        }

        if (repo.hasServiceUsage(request.periodId(), request.roomServiceId())) {
            throw UsageFailure.conflict("SERVICE_USAGE_ALREADY_EXISTS", "Cặp kỳ–dịch vụ này đã được ghi nhận dữ liệu trước đó. Không cho phép ghi đè hoặc sửa trong chức năng này.");
        }

        if (repo.hasMatchingAdjustmentFee(request.periodId(), serviceInfo.serviceName())) {
            throw UsageFailure.conflict("DUPLICATE_FEE_SOURCE", "Khoản chi phí thực tế này đã được ghi nhận bằng khoản phí phát sinh của kỳ. Một khoản phí chỉ có một nguồn duy nhất.");
        }

        UUID usageId = UUID.randomUUID();
        var now = clock.instant();
        repo.insertServiceUsage(usageId, request.periodId(), request.roomServiceId(), null, request.amount(), actor.accountId(), now);

        return new UsageDtos.SavedUsageResponse(
            usageId,
            request.periodId(),
            request.roomServiceId(),
            serviceInfo.serviceName(),
            null,
            request.amount(),
            now
        );
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public UsageDtos.SavedAdjustmentResponse addFeeAdjustment(UsageRequests.AddFeeAdjustment request) {
        request.validate();
        var actor = access.require();

        lockAndValidatePeriod(request.periodId(), actor.hostId());
        validateOptimisticVersion(request.periodId(), request.concurrencyVersion());

        if (repo.hasMatchingAdjustmentFee(request.periodId(), request.description())) {
            throw UsageFailure.conflict("DUPLICATE_FEE_SOURCE", "Khoản phí phát sinh với nội dung này đã được ghi nhận trong kỳ.");
        }

        UUID adjId = UUID.randomUUID();
        var now = clock.instant();
        repo.insertPeriodAdjustment(adjId, request.periodId(), "FEE", request.description(), request.amount(), actor.accountId(), now);

        return new UsageDtos.SavedAdjustmentResponse(
            adjId,
            request.periodId(),
            "FEE",
            request.description().trim(),
            request.amount(),
            now
        );
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public UsageDtos.SavedAdjustmentResponse addDiscountAdjustment(UsageRequests.AddDiscountAdjustment request) {
        request.validate();
        var actor = access.require();

        lockAndValidatePeriod(request.periodId(), actor.hostId());
        validateOptimisticVersion(request.periodId(), request.concurrencyVersion());

        UUID adjId = UUID.randomUUID();
        var now = clock.instant();
        if (Boolean.TRUE.equals(request.rentDiscount())) {
            if (repo.hasActiveRentWaiver(request.periodId()))
                throw UsageFailure.conflict("RENT_ALREADY_WAIVED", "Kỳ đã được miễn toàn bộ tiền thuê.");
            repo.insertRentDiscount(adjId, request.periodId(), request.description(), request.amount(), actor.accountId(), now);
        } else {
            repo.insertPeriodAdjustment(adjId, request.periodId(), "DISCOUNT", request.description(), request.amount(), actor.accountId(), now);
        }

        return new UsageDtos.SavedAdjustmentResponse(
            adjId,
            request.periodId(),
            "DISCOUNT",
            request.description().trim(),
            request.amount(),
            now
        );
    }

    private UsageRepository.LockedPeriod lockAndValidatePeriod(UUID periodId, UUID hostId) {
        var period = repo.lockPeriodForUpdate(periodId)
            .orElseThrow(() -> UsageFailure.missing("Không tìm thấy kỳ tính phí"));

        if (!Objects.equals(period.hostId(), hostId)) {
            throw UsageFailure.missing("Kỳ tính phí không thuộc phạm vi quản lý");
        }

        if (!"OPEN".equalsIgnoreCase(period.status())) {
            throw UsageFailure.conflict("PERIOD_SEALED_OR_INVOICE_ISSUED", "Kỳ tính tiền đã khóa (SEALED). Không thể thêm dữ liệu.");
        }

        var invoiceLifecycle = repo.getInvoiceLifecycle(periodId);
        if (invoiceLifecycle.isPresent() && "ISSUED".equalsIgnoreCase(invoiceLifecycle.get())) {
            throw UsageFailure.conflict("PERIOD_SEALED_OR_INVOICE_ISSUED", "Hóa đơn liên quan đã phát hành (ISSUED). Không thể thêm dữ liệu.");
        }

        return period;
    }

    private void validateOptimisticVersion(UUID periodId, String providedVersion) {
        if (providedVersion != null && !providedVersion.isBlank()) {
            var currentContext = queries.getContext(periodId);
            if (!providedVersion.equals(currentContext.concurrencyVersion())) {
                throw UsageFailure.conflict("CONTEXT_STALE_CONCURRENCY_CONFLICT", "Dữ liệu bối cảnh đã thay đổi bởi một thao tác khác. Vui lòng tải lại dữ liệu trước khi thực hiện.");
            }
        }
    }
}
