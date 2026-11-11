package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DepositContractRepository extends JpaRepository<DepositContract, UUID>, JpaSpecificationExecutor<DepositContract> {

    Optional<DepositContract> findByIdAndHost_Id(UUID id, UUID hostId);

    boolean existsByRoom_IdAndStatus(UUID roomId, DepositStatus status);

    List<DepositContract> findAllByHost_IdOrderByCreatedAtDesc(UUID hostId);

    Page<DepositContract> findAllByHost_Id(UUID hostId, Pageable pageable);
}

