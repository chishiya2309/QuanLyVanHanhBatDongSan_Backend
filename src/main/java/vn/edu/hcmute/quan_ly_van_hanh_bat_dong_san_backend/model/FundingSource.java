package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.ColumnTransformer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;

import java.util.UUID;

@Entity(name="FundingSource")
@Table(name="funding_sources",uniqueConstraints={
        @UniqueConstraint(name="uk_funding_host_name",columnNames={"host_id","name_key"}),
        @UniqueConstraint(name="uk_funding_host_bank_account",columnNames={"host_id","bank_code","account_number"})}) @Getter
public class FundingSource {
    @Id private UUID id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="host_id",nullable=false) private Host host;
    @Column(nullable=false,length=100) private String name;
    @ColumnTransformer(write="lower(?)")
    @Column(name="name_key",nullable=false,length=200) private String nameKey;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=10) private FundingType type;
    @Embedded private BankDetails bankDetails;
    @Column(nullable=false) private boolean active;
    @Version private long version;
    @org.hibernate.annotations.ColumnDefault("0")
    @Column(name="policy_version",nullable=false,insertable=false,updatable=false) private long policyVersion;
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name="history_locked",nullable=false,insertable=false,updatable=false) private boolean historyLocked;
    protected FundingSource() {}
    public static FundingSource create(UUID id, Host host, String name, FundingType type, BankDetails details) {
        var source=new FundingSource();
        source.id=id; source.host=host; source.name=name; source.nameKey=name;
        source.type=type; source.bankDetails=details; source.active=true;
        return source;
    }
    public void update(String name, BankDetails details) {
        this.name=name; this.nameKey=name; this.bankDetails=details;
    }
    public void changeStatus(boolean active) { this.active=active; }
}
