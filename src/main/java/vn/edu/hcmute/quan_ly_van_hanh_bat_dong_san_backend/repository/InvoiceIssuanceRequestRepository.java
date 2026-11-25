package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceIssuanceRequest;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceIssuanceRequestRepository extends JpaRepository<InvoiceIssuanceRequest, InvoiceIssuanceRequest.IdKey> {

    @Modifying
    @Query(value = """
        insert into invoice_issuance_requests(host_id, request_key, invoice_id, request_hash, status, created_at, updated_at)
        values (:hostId, :requestKey, :invoiceId, :requestHash, 'PROCESSING', :now, :now)
        on conflict (host_id, request_key) do nothing
        """, nativeQuery = true)
    int reserve(@Param("hostId") UUID hostId,
                @Param("requestKey") String requestKey,
                @Param("invoiceId") UUID invoiceId,
                @Param("requestHash") String requestHash,
                @Param("now") Instant now);

    @Query(value = """
        select * from invoice_issuance_requests
        where host_id = :hostId and request_key = :requestKey
        for update
        """, nativeQuery = true)
    Optional<InvoiceIssuanceRequest> lockByKey(@Param("hostId") UUID hostId, @Param("requestKey") String requestKey);

    @Modifying
    @Query(value = """
        update invoice_issuance_requests
        set status = 'COMPLETED', response_payload = cast(:payload as jsonb), updated_at = :now
        where host_id = :hostId and request_key = :requestKey
        """, nativeQuery = true)
    int markCompleted(@Param("hostId") UUID hostId,
                      @Param("requestKey") String requestKey,
                      @Param("payload") String payload,
                      @Param("now") Instant now);

    @Query(value = """
        select * from invoice_issuance_requests
        where invoice_id = :invoiceId and host_id = :hostId and status = 'COMPLETED'
        order by created_at desc limit 1
        """, nativeQuery = true)
    Optional<InvoiceIssuanceRequest> findLatestCompletedForInvoice(@Param("invoiceId") UUID invoiceId,
                                                                   @Param("hostId") UUID hostId);
}
