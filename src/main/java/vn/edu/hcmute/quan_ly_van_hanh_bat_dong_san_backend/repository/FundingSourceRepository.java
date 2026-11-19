package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;

public interface FundingSourceRepository extends JpaRepository<FundingSource, UUID> {
    @Query("""
        select s from FundingSource s where s.host.id=:host
          and (:type is null or s.type=:type) and (:active is null or s.active=:active)
        order by s.nameKey,s.id
        """)
    List<FundingSource> list(UUID host, FundingType type, Boolean active);

    Optional<FundingSource> findByIdAndHostId(UUID id, UUID host);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from FundingSource s where s.id=:id and s.host.id=:host")
    Optional<FundingSource> lock(UUID host, UUID id);

    boolean existsByIdAndHostIdNot(UUID id, UUID host);

    interface Usage {
        UUID getId();
        boolean getUsed();
    }

    @Query("""
        select s.id as id, case when
          exists(select p.id from FundingPayment p where p.source=s)
          or exists(select c.id from FundingCashEntry c where c.source=s)
          or exists(select b.id from FundingBankTransfer b where b.source=s)
          then true else false end as used
        from FundingSource s where s.host.id=:host and s.id in :ids
        """)
    List<Usage> usage(UUID host, Collection<UUID> ids);
}
