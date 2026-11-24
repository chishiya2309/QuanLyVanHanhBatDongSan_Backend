package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;

@Entity(name="FundingBankTransfer") @Table(name="bank_transfers",uniqueConstraints=
        @UniqueConstraint(name="uk_bank_transfer_external",columnNames={"source_id","provider","external_id"})) @Getter
public class BankTransfer extends FinancialRecord {
    @Column(name="external_id",nullable=false,length=255) private String externalId;
    @Column(nullable=false,length=50) private String provider;
    @Column(nullable=false,length=10) private String direction;
    @Column(nullable=false,length=30) private String status;
    @Column(length=1000) private String content;
    @Column(name="occurred_at",nullable=false) private Instant occurredAt;
    @Column(name="received_at",nullable=false) private Instant receivedAt;
    protected BankTransfer() {}
}
