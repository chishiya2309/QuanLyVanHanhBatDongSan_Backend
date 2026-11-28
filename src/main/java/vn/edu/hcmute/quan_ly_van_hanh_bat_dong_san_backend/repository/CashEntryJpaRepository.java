package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CashEntryJpaRepository extends JpaRepository<CashEntry, UUID>, JpaSpecificationExecutor<CashEntry> {
    boolean existsByHostId(UUID hostId);

    Optional<CashEntry> findByIdAndHostId(UUID id, UUID hostId);

    Optional<CashEntry> findByPayment_Id(UUID paymentId);

    List<CashEntry> findByHostIdAndTransferIdOrderByDirectionAsc(UUID hostId, UUID transferId);

    Optional<CashEntry> findFirstByHostIdAndAdjustsIdAndCorrectionKind(UUID hostId, UUID adjustsId, String correctionKind);

    @Query("""
            SELECT COUNT(c) > 0 FROM FundingCashEntry c
            WHERE c.hostId = :hostId AND c.adjustsId = :entryId AND c.correctionKind = 'REVERSAL'
            """)
    boolean isEntryReversed(@Param("hostId") UUID hostId, @Param("entryId") UUID entryId);

    @Query("""
            SELECT COALESCE(SUM(CASE WHEN c.correctionKind = 'REVERSAL' THEN -c.amount ELSE c.amount END), 0)
            FROM FundingCashEntry c
            WHERE c.hostId = :hostId AND c.depositId = :depositId AND c.origin = :origin
            """)
    long sumDepositAmountByOrigin(@Param("hostId") UUID hostId, @Param("depositId") UUID depositId, @Param("origin") String origin);

    @Query("""
            SELECT COALESCE(SUM(CASE WHEN c.correctionKind = 'REVERSAL' THEN -c.amount ELSE c.amount END), 0)
            FROM FundingCashEntry c
            WHERE c.hostId = :hostId AND c.rentalContractId = :rentalContractId AND c.origin = 'DEPOSIT_RECEIPT'
            """)
    long sumRentalDepositReceipts(@Param("hostId") UUID hostId, @Param("rentalContractId") UUID rentalContractId);

    @Query("""
            SELECT COALESCE(SUM(CASE WHEN c.correctionKind = 'REVERSAL' THEN -c.amount ELSE c.amount END), 0)
            FROM FundingCashEntry c
            WHERE c.hostId = :hostId AND c.settlementId = :settlementId AND c.origin = 'DEPOSIT_REFUND'
            """)
    long sumSettlementRefunds(@Param("hostId") UUID hostId, @Param("settlementId") UUID settlementId);
}
