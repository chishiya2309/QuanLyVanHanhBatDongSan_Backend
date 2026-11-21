package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateVersion;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, UUID> {

    Optional<TemplateVersion> findByIdAndTemplate_Host_Id(UUID id, UUID hostId);

    Optional<TemplateVersion> findFirstByTemplate_IdOrderByVersionNoDesc(UUID templateId);

    List<TemplateVersion> findByTemplate_IdOrderByVersionNoDesc(UUID templateId);

    @Query("SELECT COALESCE(MAX(tv.versionNo), 0) FROM TemplateVersion tv WHERE tv.template.id = :templateId")
    int findMaxVersionNoByTemplateId(@Param("templateId") UUID templateId);
}

