package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding.FundingDtos.*;

@Service @RequiredArgsConstructor @Slf4j
public class FundingService {
    private final FundingAccess access;
    private final FundingRepository repo;
    @Transactional(readOnly=true)
    public List<Source> list(FundingType type,Boolean active) {return repo.list(access.requireHost(),type,active);}
    @Transactional(readOnly=true)
    public List<Bank> banks() {access.requireHost();return repo.banks();}
    @Transactional(readOnly=true)
    public Source get(UUID id) {return require(access.requireHost(),id,false).source();}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Impact impact(UUID id) {
        var host=access.requireHost(); return impact(require(host,id,false),repo.affected(host,id));
    }
    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    public Source create(FundingRequests.Create c) {
        var host=access.requireHost(); validateBank(c.type(),c.bankDetails());
        var id=UUID.randomUUID(); repo.insert(id,host,c);return require(host,id,false).source();
    }
    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    public Source update(UUID id,FundingRequests.Update update) {
        var host=access.requireHost();var old=require(host,id,true).source();
        if(old.version()!=update.version()) throw FundingFailure.stale();
        if(update.bankPresent() && old.hasTransactions())
            throw FundingFailure.conflict("FUNDING_BANK_DETAILS_LOCKED",FundingFailure.BANK_LOCKED);
        var bank=update.bankPresent()?update.bankDetails():old.bankDetails();
        validateBank(old.type(),bank);
        repo.update(host,old,update.namePresent()?update.name():old.name(),bank);
        return require(host,id,false).source();
    }
    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    public Source changeStatus(UUID id,FundingRequests.ChangeStatus change) {
        var host=access.requireHost();var state=require(host,id,true);var old=state.source();
        if(old.version()!=change.version()) throw FundingFailure.stale();
        if(!Boolean.TRUE.equals(change.confirmed())) throw FundingFailure.invalid("confirmed","Vui lòng xác nhận thao tác");
        if(!change.active()) {
            var current=impact(state,repo.affected(host,id));
            if(!Objects.equals(current.confirmationToken(),change.confirmationToken()))
                throw FundingFailure.conflict("FUNDING_IMPACT_CHANGED","Các phòng bị ảnh hưởng đã thay đổi. Vui lòng kiểm tra và xác nhận lại.");
        }
        if(old.active()!=change.active()) repo.status(host,old,change.active());
        return require(host,id,false).source();
    }
    private void validateBank(FundingType type,Details b) {
        if(type==FundingType.CASH && b!=null) throw FundingFailure.invalid("bankDetails","Nguồn tiền mặt không có thông tin ngân hàng");
        if(type==FundingType.BANK && b==null) throw FundingFailure.invalid("bankDetails","Nguồn ngân hàng bắt buộc có đầy đủ thông tin ngân hàng");
        if(b!=null && !repo.bankExists(b.bankCode())) throw FundingFailure.invalid("bankDetails.bankCode","Ngân hàng không thuộc danh mục được hỗ trợ");
    }
    private FundingRepository.State require(UUID host,UUID id,boolean lock) {
        return repo.find(host,id,lock).orElseThrow(()-> {
            if(repo.belongsToAnotherHost(id,host)) log.warn("Funding source scope violation: hostId={}, sourceId={}",host,id);
            return FundingFailure.missing();
        });
    }
    private Impact impact(FundingRepository.State state,List<AffectedRoom> rooms) {
        var s=state.source();
        // Length-prefixed strings avoid ambiguous concatenation. policyVersion also detects remove/re-add (ABA).
        var canonical=new StringBuilder(s.id()+":"+s.version()+":"+s.active()+":"+state.policyVersion());
        for(var r:rooms) for(String value:List.of(r.roomId().toString(),r.roomCode(),r.roomName(),r.buildingName(),r.defaultRole()))
            canonical.append(':').append(value.length()).append(':').append(value);
        String token;
        try { token=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.toString().getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException e) {throw new IllegalStateException(e);}
        return new Impact(s.id(),s.active(),s.version(),rooms,rooms.size(),rooms.isEmpty()
                ?"Xác nhận ngừng hoạt động nguồn tiền?"
                :"Nguồn tiền đang là mặc định của "+rooms.size()+" phòng. Các phòng liên quan cần được cập nhật nguồn mặc định mới.",token);
    }
}
