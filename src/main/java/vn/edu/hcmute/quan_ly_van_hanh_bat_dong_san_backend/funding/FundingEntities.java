package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;

/** UC40 persistence mappings. PostgreSQL triggers also protect financial history. */
public final class FundingEntities {
    @Entity(name="SupportedBank") @Table(name="supported_banks") @Getter
    public static class Bank {
        @Id @Column(name="bank_code",length=30) private String bankCode;
        @Column(nullable=false,length=255) private String name;
        @Column(name="reference_url",nullable=false,length=255) private String referenceUrl;
        protected Bank() {}
    }
    @Entity(name="FundingSource") @Table(name="funding_sources",uniqueConstraints={
            @UniqueConstraint(name="uk_funding_host_name",columnNames={"host_id","name_key"}),
            @UniqueConstraint(name="uk_funding_host_bank_account",columnNames={"host_id","bank_code","account_number"})}) @Getter
    public static class FundingSource {
        @Id private UUID id;
        @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="host_id",nullable=false) private Host host;
        @Column(nullable=false,length=100) private String name;
        @org.hibernate.annotations.ColumnTransformer(write="lower(?)")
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
    @MappedSuperclass @Getter
    public abstract static class FinancialRecord {
        @Id private UUID id;
        @Column(name="host_id",nullable=false) private UUID hostId;
        @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="source_id",nullable=false) private FundingSource source;
        @Column(nullable=false) private long amount;
    }
    @Entity(name="FundingPayment") @Table(name="payments") @Getter
    public static class Payment extends FinancialRecord {
        @Column(name="invoice_id") private UUID invoiceId;
        @Column(nullable=false,length=20) private String method;
        @Column(nullable=false,length=20) private String status;
        @Column(name="paid_at",nullable=false) private Instant paidAt;
        protected Payment() {}
    }
    @Entity(name="FundingCashEntry") @Table(name="cash_entries") @Getter
    public static class CashEntry extends FinancialRecord {
        @Column(nullable=false,length=10) private String direction;
        @Column(nullable=false,length=30) private String origin;
        @Column(name="affects_profit",nullable=false) private boolean affectsProfit;
        @Column(name="occurred_at",nullable=false) private Instant occurredAt;
        @Column(name="recorded_at",nullable=false) private Instant recordedAt;
        @Column(length=500) private String note;
        protected CashEntry() {}
    }
    @Entity(name="FundingBankTransfer") @Table(name="bank_transfers",uniqueConstraints=
            @UniqueConstraint(name="uk_bank_transfer_external",columnNames={"source_id","provider","external_id"})) @Getter
    public static class BankTransfer extends FinancialRecord {
        @Column(name="external_id",nullable=false,length=255) private String externalId;
        @Column(nullable=false,length=50) private String provider;
        @Column(nullable=false,length=10) private String direction;
        @Column(nullable=false,length=30) private String status;
        @Column(length=1000) private String content;
        @Column(name="occurred_at",nullable=false) private Instant occurredAt;
        @Column(name="received_at",nullable=false) private Instant receivedAt;
        protected BankTransfer() {}
    }
    @Entity(name="FundingRoomPaymentPolicy") @Table(name="room_payment_policies") @Getter
    public static class RoomPaymentPolicy {
        @Id @Column(name="room_id") private UUID roomId;
        @Column(name="host_id",nullable=false) private UUID hostId;
        @Column(name="allow_cash",nullable=false) private boolean allowCash;
        @Column(name="allow_transfer",nullable=false) private boolean allowTransfer;
        @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="cash_default_id") private FundingSource cashDefault;
        @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="bank_default_id") private FundingSource bankDefault;
        @Version private long version;
        protected RoomPaymentPolicy() {}
        public static RoomPaymentPolicy create(UUID roomId, UUID hostId) {
            var policy = new RoomPaymentPolicy();
            policy.roomId = roomId;
            policy.hostId = hostId;
            return policy;
        }
        public void configure(boolean allowCash, boolean allowTransfer, FundingSource cash, FundingSource bank) {
            this.allowCash = allowCash;
            this.allowTransfer = allowTransfer;
            this.cashDefault = allowCash ? cash : null;
            this.bankDefault = allowTransfer ? bank : null;
        }
    }
    private FundingEntities() {}
}
