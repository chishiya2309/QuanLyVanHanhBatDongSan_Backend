package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DocumentTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DocumentTemplateRepository
              extends JpaRepository<DocumentTemplate, UUID>, JpaSpecificationExecutor<DocumentTemplate> {

       Optional<DocumentTemplate> findByIdAndHost_Id(UUID id, UUID hostId);

       @Lock(LockModeType.PESSIMISTIC_WRITE)
       @Query("SELECT dt FROM DocumentTemplate dt WHERE dt.id = :id AND dt.host.id = :hostId")
       Optional<DocumentTemplate> findByIdAndHost_IdForUpdate(@Param("id") UUID id, @Param("hostId") UUID hostId);

       List<DocumentTemplate> findByHost_Id(UUID hostId, Sort sort);

       List<DocumentTemplate> findByHost_IdAndActive(UUID hostId, boolean active, Sort sort);

       Optional<DocumentTemplate> findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(UUID hostId,
                     TemplateType type);

       boolean existsByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(UUID hostId, TemplateType type);

       long countByHost_IdAndTypeAndActiveTrue(UUID hostId, TemplateType type);

       @Modifying
       @Query("UPDATE DocumentTemplate dt SET dt.isDefault = false WHERE dt.host.id = :hostId AND dt.type = :type AND dt.id != :excludedId")
       void unsetOtherDefaults(@Param("hostId") UUID hostId, @Param("type") TemplateType type,
                     @Param("excludedId") UUID excludedId);

       @Modifying
       @Query("UPDATE DocumentTemplate dt SET dt.isDefault = false WHERE dt.host.id = :hostId AND dt.type = :type")
       void unsetAllDefaults(@Param("hostId") UUID hostId, @Param("type") TemplateType type);

       @Query("SELECT dt FROM DocumentTemplate dt WHERE dt.host.id = :hostId " +
                     "AND (:type IS NULL OR dt.type = :type) " +
                     "AND (:active IS NULL OR dt.active = :active) " +
                     "AND (CAST(:keyword AS string) IS NULL " +
                     "     OR LOWER(dt.name) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
                     "     OR LOWER(COALESCE(dt.description, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) "
                     +
                     "ORDER BY dt.isDefault DESC, dt.updatedAt DESC")
       List<DocumentTemplate> findFiltered(@Param("hostId") UUID hostId,
                     @Param("type") TemplateType type,
                     @Param("active") Boolean active,
                     @Param("keyword") String keyword);
}
