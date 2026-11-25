package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;

@Entity(name="SupportedBank") @Table(name="supported_banks") @Getter
public class SupportedBank {
    @Id @Column(name="bank_code",length=30) private String bankCode;
    @Column(nullable=false) private String name;
    @Column(name="reference_url",nullable=false) private String referenceUrl;
    @Column(length=6) private String bin;
    protected SupportedBank() {}
}
