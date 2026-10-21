package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ExternalAuthProvider;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.ExternalIdentity;
import java.util.Optional;
import java.util.UUID;

public interface ExternalIdentityRepository extends JpaRepository<ExternalIdentity, UUID> {
    Optional<ExternalIdentity> findByProviderAndProviderSubject(ExternalAuthProvider provider, String subject);
    boolean existsByAccountIdAndProvider(UUID accountId, ExternalAuthProvider provider);
}
