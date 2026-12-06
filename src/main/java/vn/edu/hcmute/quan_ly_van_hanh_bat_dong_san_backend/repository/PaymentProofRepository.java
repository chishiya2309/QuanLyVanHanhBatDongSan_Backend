package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentProofRepository extends JpaRepository<PaymentProof, UUID> {

    Optional<PaymentProof> findByIdAndHostId(UUID id, UUID hostId);

    boolean existsByIdAndHostIdNot(UUID id, UUID hostId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentProof p where p.id = :id and p.hostId = :hostId")
    Optional<PaymentProof> lockByIdAndHostId(@Param("id") UUID id, @Param("hostId") UUID hostId);

    @Query("""
        select count(p) > 0 from PaymentProof p
        where p.fileHash = :fileHash and p.status <> vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus.REPLACED
        """)
    boolean existsActiveByFileHash(@Param("fileHash") String fileHash);

    @Query("""
        select count(p) > 0 from PaymentProof p
        where p.bankTransactionRef = :ref and p.status <> vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus.REPLACED
        """)
    boolean existsActiveByBankTransactionRef(@Param("ref") String ref);

    Optional<PaymentProof> findFirstByInvoiceIdAndStatusOrderByCreatedAtDesc(UUID invoiceId, ProofStatus status);

    @Query("""
        select p.invoiceId from PaymentProof p
        where p.invoiceId in :invoiceIds and p.status = vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus.PENDING_HOST_APPROVAL
        """)
    List<UUID> findPendingInvoiceIds(@Param("invoiceIds") Collection<UUID> invoiceIds);
}
