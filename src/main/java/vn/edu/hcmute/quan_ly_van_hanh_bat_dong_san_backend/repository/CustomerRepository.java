package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Customer;
import java.util.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    Optional<Customer> findByAccountId(UUID accountId);
    Optional<Customer> findByIdAndHostId(UUID id, UUID hostId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.id=:id and c.host.id=:hostId")
    Optional<Customer> lockByIdAndHostId(@Param("id") UUID id, @Param("hostId") UUID hostId);

    @Query("""
            select c from Customer c where c.host.id=:hostId
              and (:pattern is null or lower(c.fullName) like :pattern escape '!'
                or lower(c.phone) like :pattern escape '!' or lower(c.identityNo) like :pattern escape '!')
            """)
    Page<Customer> search(@Param("hostId") UUID hostId, @Param("pattern") String pattern, Pageable pageable);

    @Query("""
            select count(c) from Customer c where c.host.id=:hostId
              and (:pattern is null or lower(c.fullName) like :pattern escape '!'
                or lower(c.phone) like :pattern escape '!' or lower(c.identityNo) like :pattern escape '!')
            """)
    long countSearch(@Param("hostId") UUID hostId, @Param("pattern") String pattern);

    @Query(value = """
            select c.* from customers c where c.host_id=:hostId
              and (cast(:pattern as varchar) is null or lower(c.full_name) like :pattern escape '!'
                or lower(c.phone) like :pattern escape '!' or lower(c.identity_no) like :pattern escape '!')
            order by c.full_name asc, c.id asc limit :size offset :offset
            """, nativeQuery = true)
    List<Customer> largeOffsetWindow(@Param("hostId") UUID hostId, @Param("pattern") String pattern,
                                    @Param("size") int size, @Param("offset") long offset);

    @Query("""
            select count(c) from Customer c where c.host.id=:hostId and c.identityType=:type and c.identityNo=:number
              and (:excludedId is null or c.id<>:excludedId)
            """)
    long countIdentity(@Param("hostId") UUID hostId, @Param("type") IdentityType type,
                       @Param("number") String number, @Param("excludedId") UUID excludedId);
    Optional<Customer> findByIdAndHost_Id(UUID id, UUID hostId);

    List<Customer> findAllByHost_IdOrderByFullNameAsc(UUID hostId);
}
