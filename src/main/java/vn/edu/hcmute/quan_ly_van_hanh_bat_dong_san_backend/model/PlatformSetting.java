package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.SettingType;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_settings")
@Getter
@Setter
public class PlatformSetting {
    @Id
    @Column(name = "setting_key", nullable = false, length = 120, updatable = false)
    private String settingKey;

    @Column(name = "setting_value", nullable = false, columnDefinition = "text")
    private String settingValue;

    @Column(name = "default_value", nullable = false, columnDefinition = "text")
    private String defaultValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "setting_type", nullable = false, length = 20)
    private SettingType settingType;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "updated_by_account_id")
    private UUID updatedByAccountId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected PlatformSetting() {}

    public PlatformSetting(
            String settingKey,
            String settingValue,
            String defaultValue,
            SettingType settingType,
            String description) {
        this.settingKey = settingKey;
        this.settingValue = settingValue;
        this.defaultValue = defaultValue;
        this.settingType = settingType;
        this.description = description;
        this.updatedAt = Instant.now();
    }
}
