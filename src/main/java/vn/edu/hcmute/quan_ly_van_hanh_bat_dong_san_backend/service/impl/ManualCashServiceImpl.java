package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.Manual;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.Method;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.CategoryOption;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.FundingSourceOption;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.ManualCashConfirmationResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.ManualCashInitResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.StagedAttachmentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashAttachmentStaging;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntryAttachment;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashAttachmentStagingJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryAttachmentJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerWriteRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerQueryService.AttachmentResource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FileStorageService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ManualCashService;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ManualCashServiceImpl implements ManualCashService {
    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "application/pdf");
    private static final Instant MIN_OCCURRED_AT = Instant.parse("0001-01-01T00:00:00Z");
    private static final String REVERSAL_HINT = "Bạn có thể thực hiện bút toán đảo ngược tại Sổ thu chi (UC56) nếu cần điều chỉnh sai sót về sau.";

    private final FundingSourceRepository sources;
    private final CashLedgerRepository ledger;
    private final CashLedgerWriteRepository writer;
    private final CashEntryJpaRepository entryRepo;
    private final CashEntryAttachmentJpaRepository attachmentRepo;
    private final CashAttachmentStagingJpaRepository stagingRepo;
    private final FileStorageService fileStorageService;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;
    private final ObjectMapper json;

    @Override
    @Transactional(readOnly = true)
    public ManualCashInitResponse initManualForm(UUID hostId) {
        var categories = writer.listActiveManualCategories().stream()
                .map(c -> new CategoryOption(c.code(), c.name(), c.direction(), c.affectsProfit()))
                .toList();
        var activeSources = sources.list(hostId, null, true).stream()
                .map(s -> new FundingSourceOption(
                        s.getId(),
                        s.getName(),
                        s.getType(),
                        writer.availableBalance(hostId, s.getId())))
                .toList();
        return new ManualCashInitResponse(UUID.randomUUID().toString(), categories, activeSources);
    }

    @Override
    public List<StagedAttachmentResponse> stageAttachments(UUID hostId, List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn ít nhất một tệp chứng từ để tải lên.");
        }

        record PreparedFile(byte[] bytes, String fileName, String contentType) {
            @Override
            public boolean equals(Object o) {
                if (this == o) return true;
                if (!(o instanceof PreparedFile that)) return false;
                return Arrays.equals(bytes, that.bytes)
                        && Objects.equals(fileName, that.fileName)
                        && Objects.equals(contentType, that.contentType);
            }

            @Override
            public int hashCode() {
                int result = Objects.hash(fileName, contentType);
                result = 31 * result + Arrays.hashCode(bytes);
                return result;
            }

            @Override
            public String toString() {
                return "PreparedFile["
                        + "bytes=" + Arrays.toString(bytes)
                        + ", fileName=" + fileName
                        + ", contentType=" + contentType
                        + ']';
            }
        }
        List<PreparedFile> prepared = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty() || file.getSize() <= 0 || file.getSize() >= MAX_FILE_SIZE_BYTES) {
                throw new BadRequestException("Dung lượng mỗi tệp chứng từ phải lớn hơn 0 và nhỏ hơn 10 MB.");
            }
            byte[] bytes;
            try {
                bytes = file.getBytes();
            } catch (IOException e) {
                throw new BadRequestException("Không thể đọc nội dung tệp chứng từ tải lên.");
            }
            String contentType = normalizeContentType(file.getContentType(), file.getOriginalFilename(), bytes);
            String fileName = file.getOriginalFilename() != null && !file.getOriginalFilename().isBlank()
                    ? file.getOriginalFilename()
                    : "attachment";
            prepared.add(new PreparedFile(bytes, fileName, contentType));
        }

        // Store physical files outside DB transaction so no DB lock is held during file I/O.
        List<String> storedKeys = new ArrayList<>(prepared.size());
        Instant now = clock.instant();
        List<CashAttachmentStaging> toSave = new ArrayList<>(prepared.size());
        try {
            for (PreparedFile item : prepared) {
                var stored = fileStorageService.store(item.bytes(), item.fileName(), "cash-ledger/" + hostId);
                storedKeys.add(stored.fileKey());
                toSave.add(CashAttachmentStaging.create(
                        hostId,
                        stored.originalFilename(),
                        item.contentType(),
                        stored.fileSize(),
                        stored.fileKey(),
                        now
                ));
            }
            List<CashAttachmentStaging> saved = new TransactionTemplate(transactionManager)
                    .execute(status -> stagingRepo.saveAll(toSave));
            if (saved == null) {
                throw new IllegalStateException("Không thể lưu thông tin chứng từ tạm.");
            }
            return saved.stream()
                    .map(s -> new StagedAttachmentResponse(
                            s.getId(),
                            s.getFileName(),
                            s.getContentType(),
                            s.getFileSize(),
                            "/api/v1/cash-ledger/manual/attachments/" + s.getId() + "/preview"))
                    .toList();
        } catch (RuntimeException ex) {
            storedKeys.forEach(fileStorageService::deleteIfExists);
            throw ex;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AttachmentResource previewStagedAttachment(UUID hostId, UUID tempId) {
        CashAttachmentStaging staged = stagingRepo.findByIdAndHostId(tempId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tệp chứng từ tạm."));
        byte[] bytes = fileStorageService.readBytes(staged.getStorageKey());
        return new AttachmentResource(
                new ByteArrayResource(bytes),
                staged.getFileName(),
                staged.getContentType(),
                staged.getFileSize(),
                true
        );
    }

    @Override
    @Transactional
    public void discardStagedAttachments(UUID hostId, List<UUID> tempIds) {
        if (tempIds == null || tempIds.isEmpty()) {
            return;
        }
        List<CashAttachmentStaging> stagedList = stagingRepo.findAllByHostIdAndIdIn(hostId, tempIds);
        if (stagedList.isEmpty()) {
            return;
        }
        List<String> keys = stagedList.stream().map(CashAttachmentStaging::getStorageKey).toList();
        stagingRepo.deleteAllInBatch(stagedList);
        keys.forEach(fileStorageService::deleteIfExists);
    }

    @Override
    @Transactional
    public ManualCashConfirmationResponse createManualEntry(UUID hostId, UUID accountId, String idempotencyKey, Manual request) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new BadRequestException("Idempotency-Key phải có từ 1 đến 128 ký tự.");
        }
        if (request.amount() == null || request.amount() <= 0) {
            throw new BadRequestException("Số tiền giao dịch phải lớn hơn 0 VND");
        }
        Instant now = clock.instant();
        if (request.occurredAt() == null || request.occurredAt().isAfter(now) || request.occurredAt().isBefore(MIN_OCCURRED_AT)) {
            throw new BadRequestException("Ngày phát sinh giao dịch không được vượt quá thời điểm hiện tại.");
        }

        UUID entryId = writer.confirm(hostId, "MANUAL", idempotencyKey, json.writeValueAsString(request), () -> {
            var classification = writer.category(request.category());
            if (request.direction() != null && !request.direction().isBlank()) {
                String requestedDir = request.direction().trim().toUpperCase(Locale.ROOT);
                if (!Set.of("IN", "OUT").contains(requestedDir)) {
                    throw new BadRequestException("Hướng dòng tiền phải là IN hoặc OUT.");
                }
                if (!requestedDir.equals(classification.direction())) {
                    throw new BadRequestException("Danh mục thu chi không khớp với hướng dòng tiền đã chọn.");
                }
            }

            var scope = ledger.scope(hostId, request.areaId(), request.buildingId(), request.roomId());
            var property = new CashEntry.Property(scope.areaId(), scope.buildingId(), scope.roomId());

            FundingSource source = sources.lock(hostId, request.sourceId())
                    .orElseThrow(() -> new ResourceNotFoundException("Nguồn tiền không tồn tại trong phạm vi quản lý."));
            if (!source.isActive()) {
                throw new BadRequestException("Nguồn tiền đã ngừng hoạt động hoặc không khả dụng.");
            }
            validateMethodCompatibility(source.getType(), request.method());

            if ("OUT".equals(classification.direction()) && !request.confirmOverdraft()) {
                BigDecimal currentBalance = writer.availableBalance(hostId, source.getId());
                if (BigDecimal.valueOf(request.amount()).compareTo(currentBalance) > 0) {
                    throw FundingFailure.conflict(
                            "OVERDRAFT_CONFIRMATION_REQUIRED",
                            "Số tiền chi vượt quá số dư hiện có của nguồn tiền, số dư sau giao dịch sẽ bị âm. Bạn có muốn tiếp tục ghi nhận không?"
                    );
                }
            }

            var links = new CashEntry.Links(null, null, null, null, null, null);
            UUID createdId = writer.insert(new CashEntry(
                    hostId,
                    source,
                    request.amount(),
                    classification,
                    request.occurredAt(),
                    now,
                    accountId,
                    request.method().name(),
                    property,
                    links,
                    request.note()
            ));

            if (request.attachmentIds() != null && !request.attachmentIds().isEmpty()) {
                Set<UUID> uniqueIds = new LinkedHashSet<>(request.attachmentIds());
                List<CashAttachmentStaging> stagedList = stagingRepo.findAllByHostIdAndIdIn(hostId, uniqueIds);
                if (stagedList.size() != uniqueIds.size()) {
                    throw new BadRequestException("Một hoặc nhiều tệp chứng từ không tồn tại hoặc không thuộc quyền sở hữu của bạn.");
                }
                List<CashEntryAttachment> attachments = stagedList.stream()
                        .map(s -> CashEntryAttachment.create(
                                hostId,
                                createdId,
                                s.getFileName(),
                                s.getContentType(),
                                s.getFileSize(),
                                s.getStorageKey(),
                                now
                        ))
                        .toList();
                attachmentRepo.saveAll(attachments);
                stagingRepo.deleteAllInBatch(stagedList);
            }

            return createdId;
        });

        CashEntry savedEntry = entryRepo.findByIdAndHostId(entryId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy giao dịch thu chi vừa tạo."));
        BigDecimal resultingBalance = writer.availableBalance(hostId, savedEntry.getSource().getId());
        int attachmentCount = attachmentRepo.findByHostIdAndEntryIdOrderByCreatedAtAsc(hostId, entryId).size();

        return new ManualCashConfirmationResponse(
                entryId,
                savedEntry.getDirection(),
                savedEntry.getAmount(),
                savedEntry.isAffectsProfit(),
                resultingBalance,
                attachmentCount,
                REVERSAL_HINT
        );
    }

    private static void validateMethodCompatibility(FundingType sourceType, Method method) {
        boolean valid = switch (sourceType) {
            case CASH -> method == Method.CASH;
            case BANK -> method == Method.BANK_TRANSFER || method == Method.PAYOS;
        };
        if (!valid) {
            throw new BadRequestException("Phương thức thanh toán không tương thích với loại nguồn tiền đã chọn.");
        }
    }

    private static String normalizeContentType(String declaredType, String originalFilename, byte[] bytes) {
        String type = declaredType == null ? "" : declaredType.toLowerCase(Locale.ROOT).trim();
        if ("image/jpg".equals(type)) {
            type = "image/jpeg";
        }
        if (!ALLOWED_CONTENT_TYPES.contains(type)) {
            throw new BadRequestException("Định dạng tệp chứng từ không được hỗ trợ. Chỉ chấp nhận JPEG, PNG, PDF.");
        }
        String ext = "";
        if (originalFilename != null) {
            int dot = originalFilename.lastIndexOf('.');
            if (dot >= 0) {
                ext = originalFilename.substring(dot).toLowerCase(Locale.ROOT);
            }
        }
        boolean matchesMagic = switch (type) {
            case "image/jpeg" -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF
                    && (ext.isEmpty() || ".jpg".equals(ext) || ".jpeg".equals(ext));
            case "image/png" -> bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 0x50
                    && bytes[2] == 0x4E
                    && bytes[3] == 0x47
                    && (ext.isEmpty() || ".png".equals(ext));
            case "application/pdf" -> bytes.length >= 5
                    && bytes[0] == '%'
                    && bytes[1] == 'P'
                    && bytes[2] == 'D'
                    && bytes[3] == 'F'
                    && bytes[4] == '-'
                    && (ext.isEmpty() || ".pdf".equals(ext));
            default -> false;
        };
        if (!matchesMagic) {
            throw new BadRequestException("Nội dung tệp không khớp với định dạng JPEG, PNG hoặc PDF hợp lệ.");
        }
        return type;
    }
}
