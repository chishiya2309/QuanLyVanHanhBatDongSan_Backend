package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.util.UUID;

@Entity(name="FundingRoomPaymentPolicy")
@Table(name="room_payment_policies")
@Getter
public class RoomPaymentPolicy {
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
