package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FundingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AutomaticPaymentRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.BankDetails;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FundingRequests;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FundingDtos.*;

@Service @RequiredArgsConstructor @Slf4j
public class FundingServiceImpl implements FundingService {
    private final FundingAccess access;
    private final FundingRepository repo;
    private final AutomaticPaymentRepository automaticPayments;
    private final Clock clock;
    @Transactional(readOnly=true)
    @Override
    public List<Source> list(FundingType type,Boolean active) {return repo.list(access.requireHost(),type,active).stream().map(FundingServiceImpl::response).toList();}
    @Transactional(readOnly=true)
    @Override
    public List<Bank> banks() {access.requireHost();return repo.banks().stream().map(b -> new Bank(b.getBankCode(), b.getName())).toList();}
    @Transactional(readOnly=true)
    @Override
    public Source get(UUID id) {return response(require(access.requireHost(),id,false));}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    @Override
    public Impact impact(UUID id) {
        var host=access.requireHost(); return impact(require(host,id,false),affectedRooms(host,id));
    }
    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    @Override
    public Source create(FundingRequests.Create c) {
        var host=access.requireHost(); validateBank(c.type(),c.bankDetails());
        var id=UUID.randomUUID(); repo.insert(id, host, c.name(), c.type(), bankDetails(c.bankDetails()));return response(require(host,id,false));
    }
    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    @Override
    public Source update(UUID id,FundingRequests.Update update) {
        var host=access.requireHost();
        var old=response(require(host,id,true));
        if(old.version()!=update.version()) throw FundingFailure.stale();
        if(update.bankPresent() && old.hasTransactions())
            throw FundingFailure.conflict("FUNDING_BANK_DETAILS_LOCKED",FundingFailure.BANK_LOCKED);
        var bank=update.bankPresent()?update.bankDetails():old.bankDetails();
        validateBank(old.type(),bank);
        repo.update(host, id, old.version(), update.namePresent()?update.name():old.name(), bankDetails(bank));
        if (bankIdentityChanged(old.bankDetails(), bank)) {
            automaticPayments.invalidateForSourceChange(id, true, clock.instant().truncatedTo(ChronoUnit.MICROS));
        }
        return response(require(host,id,false));
    }
    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    @Override
    public Source changeStatus(UUID id,FundingRequests.ChangeStatus change) {
        var host=access.requireHost();
        var state=require(host,id,true);
        var old=response(state);
        if(old.version()!=change.version()) throw FundingFailure.stale();
        if(!Boolean.TRUE.equals(change.confirmed())) throw FundingFailure.invalid("confirmed","Vui lòng xác nhận thao tác");
        if(!change.active()) {
            var current=impact(state,affectedRooms(host,id));
            if(!Objects.equals(current.confirmationToken(),change.confirmationToken()))
                throw FundingFailure.conflict("FUNDING_IMPACT_CHANGED","Các phòng bị ảnh hưởng đã thay đổi. Vui lòng kiểm tra và xác nhận lại.");
        }
        if(old.active()!=change.active()) {
            repo.status(host, id, old.version(), change.active());
            if (!change.active()) {
                automaticPayments.invalidateForSourceChange(id, false, clock.instant().truncatedTo(ChronoUnit.MICROS));
            }
        }
        return response(require(host,id,false));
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
    private List<AffectedRoom> affectedRooms(UUID host, UUID id) {
        return repo.affected(host, id).stream()
            .map(room -> new AffectedRoom(room.getRoomId(), room.getRoomCode(), room.getRoomName(),
                room.getBuildingName(), room.getDefaultRole()))
            .toList();
    }

    private static BankDetails bankDetails(Details details) {
        return details == null ? null : new BankDetails(details.bankCode(), details.accountNumber(), details.accountHolder());
    }

    private static boolean bankIdentityChanged(Details before, Details after) {
        return before != null && after != null && (!Objects.equals(before.bankCode(), after.bankCode())
                || !Objects.equals(before.accountNumber(), after.accountNumber()));
    }

    private static Source response(FundingRepository.State state) {
        var source = state.source();
        boolean bank = source.getType() == FundingType.BANK;
        var details = source.getBankDetails();
        var bankResponse = bank ? new Details(details.getBankCode(), details.getAccountNumber(), details.getAccountHolder()) : null;
        return new Source(source.getId(), source.getName(), source.getType(), bankResponse, source.isActive(),
            state.used(), source.getVersion(), bank && !state.used());
    }

    private Impact impact(FundingRepository.State state,List<AffectedRoom> rooms) {
        var s=response(state);
        // Length-prefixed strings avoid ambiguous concatenation. policyVersion also detects remove/re-add (ABA).
        var canonical=new StringBuilder(s.id()+":"+s.version()+":"+s.active()+":"+state.source().getPolicyVersion());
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
