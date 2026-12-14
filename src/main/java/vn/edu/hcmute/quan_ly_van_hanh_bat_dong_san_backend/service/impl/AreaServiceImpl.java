package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AreaMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateAreaRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateAreaRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AreaResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AreaOperationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Area;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PropertyActivityRecord;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AccountRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AreaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AreaService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class AreaServiceImpl implements AreaService {

    private final AreaRepository areaRepository;
    private final HostRepository hostRepository;
    private final AccountRepository accountRepository;

    @Override
    public List<AreaResponse> getAreasByCurrentHost() {
        UUID hostId = getCurrentHostId();
        log.info("Lấy danh sách toàn bộ khu vực cho hostId={}", hostId);
        List<Area> areas = areaRepository.findAllByHostIdOrderByCreatedAtDesc(hostId);
        return areas.stream().map(AreaResponse::from).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AreaResponse createArea(CreateAreaRequest request) {
        SessionIdentity identity = getCurrentSessionIdentity();
        UUID hostId = identity.principal().hostId();
        UUID accountId = identity.principal().accountId();

        log.info("Bắt đầu thêm khu vực mới: name='{}', hostId={}", request.getName(), hostId);

        Host host = hostRepository.findById(hostId)
                .orElseThrow(() -> new ResourceNotFoundException(AreaMessages.AREA_NOT_FOUND_OR_FORBIDDEN));

        Account actor = accountId != null ? accountRepository.findById(accountId).orElse(null) : null;

        String name = normalizeText(request.getName());
        String description = normalizeOptionalText(request.getDescription());

        Area area = Area.builder()
                .name(name)
                .description(description)
                .active(true)
                .host(host)
                .build();

        PropertyActivityRecord initialRecord = PropertyActivityRecord.builder()
                .active(true)
                .changedAt(Instant.now())
                .actorAccount(actor)
                .build();

        area.addActivityRecord(initialRecord);

        try {
            Area savedArea = areaRepository.save(area);
            log.info("Thêm khu vực thành công: id={}, name='{}'", savedArea.getId(), savedArea.getName());
            return AreaResponse.from(savedArea);
        } catch (Exception e) {
            log.error("Lỗi khi thêm khu vực mới cho hostId={}: {}", hostId, e.getMessage(), e);
            throw new AreaOperationException(AreaMessages.CREATE_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AreaResponse updateArea(UUID id, UpdateAreaRequest request) {
        UUID hostId = getCurrentHostId();
        log.info("Bắt đầu cập nhật khu vực: id={}, hostId={}", id, hostId);

        Area area = areaRepository.findByIdAndHostId(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(AreaMessages.AREA_NOT_FOUND_OR_FORBIDDEN));

        String name = normalizeText(request.getName());
        String description = normalizeOptionalText(request.getDescription());

        area.update(name, description);

        try {
            Area updatedArea = areaRepository.save(area);
            log.info("Cập nhật khu vực thành công: id={}, name='{}'", updatedArea.getId(), updatedArea.getName());
            return AreaResponse.from(updatedArea);
        } catch (Exception e) {
            log.error("Lỗi khi cập nhật khu vực id={}: {}", id, e.getMessage(), e);
            throw new AreaOperationException(AreaMessages.UPDATE_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deactivateArea(UUID id) {
        SessionIdentity identity = getCurrentSessionIdentity();
        UUID hostId = identity.principal().hostId();
        UUID accountId = identity.principal().accountId();

        hostRepository.findByIdForUpdate(hostId)
                .orElseThrow(() -> new ResourceNotFoundException(AreaMessages.AREA_NOT_FOUND_OR_FORBIDDEN));

        log.info("Bắt đầu ngừng hoạt động khu vực: id={}, hostId={}", id, hostId);

        Area area = areaRepository.findByIdAndHostId(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(AreaMessages.AREA_NOT_FOUND_OR_FORBIDDEN));

        if (Boolean.FALSE.equals(area.getActive())) {
            throw new ConflictException(AreaMessages.ALREADY_DEACTIVATED);
        }

        area.deactivate();

        Account actor = accountId != null ? accountRepository.findById(accountId).orElse(null) : null;
        PropertyActivityRecord record = PropertyActivityRecord.builder()
                .active(false)
                .changedAt(Instant.now())
                .actorAccount(actor)
                .build();
        area.addActivityRecord(record);

        try {
            areaRepository.save(area);
            log.info("Ngừng hoạt động khu vực thành công: id={}", id);
        } catch (Exception e) {
            log.error("Lỗi khi ngừng hoạt động khu vực id={}: {}", id, e.getMessage(), e);
            throw new AreaOperationException(AreaMessages.DEACTIVATE_FAILED, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reactivateArea(UUID id) {
        SessionIdentity identity = getCurrentSessionIdentity();
        UUID hostId = identity.principal().hostId();
        UUID accountId = identity.principal().accountId();

        log.info("Bắt đầu kích hoạt lại khu vực: id={}, hostId={}", id, hostId);

        Area area = areaRepository.findByIdAndHostId(id, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(AreaMessages.AREA_NOT_FOUND_OR_FORBIDDEN));

        if (Boolean.TRUE.equals(area.getActive())) {
            throw new ConflictException(AreaMessages.ALREADY_ACTIVE);
        }

        area.activate();

        Account actor = accountId != null ? accountRepository.findById(accountId).orElse(null) : null;
        PropertyActivityRecord record = PropertyActivityRecord.builder()
                .active(true)
                .changedAt(Instant.now())
                .actorAccount(actor)
                .build();
        area.addActivityRecord(record);

        try {
            areaRepository.save(area);
            log.info("Kích hoạt lại khu vực thành công: id={}", id);
        } catch (Exception e) {
            log.error("Lỗi khi kích hoạt lại khu vực id={}: {}", id, e.getMessage(), e);
            throw new AreaOperationException(AreaMessages.REACTIVATE_FAILED, e);
        }
    }

    private SessionIdentity getCurrentSessionIdentity() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof SessionIdentity identity)) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, "Chưa xác thực danh tính");
        }
        if (identity.principal() == null || identity.principal().hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, AreaMessages.AREA_NOT_FOUND_OR_FORBIDDEN);
        }
        return identity;
    }

    private UUID getCurrentHostId() {
        return getCurrentSessionIdentity().principal().hostId();
    }

    private String normalizeText(String input) {
        return input == null ? null : input.trim();
    }

    private String normalizeOptionalText(String input) {
        if (input == null) {
            return null;
        }
        String trimmed = input.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
