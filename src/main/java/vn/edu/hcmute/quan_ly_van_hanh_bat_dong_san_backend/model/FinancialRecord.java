package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.util.UUID;

@MappedSuperclass @Getter
public abstract class FinancialRecord {
    @Id private UUID id;
    @Column(name="host_id",nullable=false) private UUID hostId;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="source_id",nullable=false) private FundingSource source;
    @Column(nullable=false) private long amount;

    protected FinancialRecord() {}

    protected FinancialRecord(UUID hostId, FundingSource source, long amount) {
        this.id = UUID.randomUUID();
        this.hostId = hostId;
        this.source = source;
        this.amount = amount;
    }
}
