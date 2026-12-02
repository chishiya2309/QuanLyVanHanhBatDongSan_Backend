package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CashEntryDocumentDataExtractorTest {

    @Mock private EntityManager entityManager;
    @Mock private CashEntryJpaRepository cashEntryRepository;
    @Mock private HostRepository hostRepository;
    @Mock private Query nativeQuery;

    private CashEntryDocumentDataExtractor extractor;

    private final UUID hostId = UUID.randomUUID();
    private final UUID entryId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        extractor = new CashEntryDocumentDataExtractor(entityManager, cashEntryRepository, hostRepository);
        lenient().when(entityManager.createNativeQuery(anyString())).thenReturn(nativeQuery);
        lenient().when(nativeQuery.setParameter(anyString(), any())).thenReturn(nativeQuery);
        lenient().when(nativeQuery.setMaxResults(anyInt())).thenReturn(nativeQuery);
        lenient().when(nativeQuery.getResultList()).thenReturn(Collections.emptyList());
    }

    @Test
    void extract_internalTransfer_populatesTransferSummaryAndBothSources() {
        UUID transferId = UUID.randomUUID();
        FundingSource cashSource = mock(FundingSource.class);
        when(cashSource.getName()).thenReturn("Quỹ tiền mặt");
        FundingSource bankSource = mock(FundingSource.class);
        when(bankSource.getName()).thenReturn("Vietcombank");

        CashEntry outEntry = mockEntry("OUT", "INTERNAL_TRANSFER", 500_000L, cashSource, transferId);
        CashEntry inEntry = mockEntry("IN", "INTERNAL_TRANSFER", 500_000L, bankSource, transferId);

        Host host = mock(Host.class);
        when(host.getBusinessName()).thenReturn("Nhà trọ Minh Anh");
        when(host.getBusinessPhone()).thenReturn("0901234567");
        when(host.getOfficeAddress()).thenReturn("123 Võ Văn Ngân");
        when(host.getBusinessEmail()).thenReturn("host@minhanh.vn");
        when(hostRepository.findById(hostId)).thenReturn(Optional.of(host));
        when(cashEntryRepository.findByHostIdAndTransferIdOrderByDirectionAsc(hostId, transferId))
                .thenReturn(List.of(inEntry, outEntry));

        DocumentData data = extractor.extract(outEntry, TemplateType.DISBURSEMENT);

        assertEquals("PHIẾU CHI", data.getValues().get("voucherType"));
        assertEquals("500.000 VND", data.getValues().get("amountNumber"));
        assertEquals("Quỹ tiền mặt", data.getValues().get("fromSourceName"));
        assertEquals("Vietcombank", data.getValues().get("toSourceName"));
        assertTrue(data.getValues().get("transferNote").contains("điều chuyển quỹ nội bộ"));
        assertEquals("Chi phí chung", data.getValues().get("propertyScopeLabel"));
        assertEquals("Nhà trọ Minh Anh", data.getValues().get("hostName"));
    }

    @Test
    void extract_missingCoreAmount_throwsBadRequest() {
        CashEntry invalid = mockEntry("OUT", "MANUAL", 0L, null, null);
        assertThrows(BadRequestException.class, () -> extractor.extract(invalid, TemplateType.DISBURSEMENT));
    }

    private CashEntry mockEntry(String direction, String origin, long amount, FundingSource source, UUID transferId) {
        CashEntry entry = mock(CashEntry.class);
        lenient().when(entry.getId()).thenReturn(entryId);
        lenient().when(entry.getHostId()).thenReturn(hostId);
        lenient().when(entry.getDirection()).thenReturn(direction);
        lenient().when(entry.getOrigin()).thenReturn(origin);
        lenient().when(entry.getAmount()).thenReturn(amount);
        lenient().when(entry.getOccurredAt()).thenReturn(Instant.parse("2026-11-20T03:00:00Z"));
        lenient().when(entry.getSource()).thenReturn(source);
        lenient().when(entry.getTransferId()).thenReturn(transferId);
        lenient().when(entry.getMethod()).thenReturn("CASH");
        return entry;
    }
}
