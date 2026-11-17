package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import java.util.*;
import java.util.stream.Collectors;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding.FundingDtos.*;

@Repository @RequiredArgsConstructor
public class FundingRepository {
    private final EntityManager entities;
    private final FundingSourceRepository sources;
    private final SupportedBankRepository banks;
    private final FundingPolicyRepository policies;

    public record State(Source source,long policyVersion) {}

    public List<Source> list(UUID host,FundingType type,Boolean active) {
        var found=sources.list(host,type,active);
        if(found.isEmpty()) return List.of();
        var usage=sources.usage(host,found.stream().map(FundingEntities.FundingSource::getId).toList())
                .stream().collect(Collectors.toMap(FundingSourceRepository.Usage::getId,FundingSourceRepository.Usage::getUsed));
        return found.stream().map(s->state(s,usage.getOrDefault(s.getId(),false)).source()).toList();
    }
    public Optional<State> find(UUID host,UUID id,boolean lock) {
        var found=lock?sources.lock(host,id):sources.findByIdAndHostId(id,host);
        return found.map(s->{
            // Read again after a lock wait, even if this entity was already managed.
            if(lock) entities.refresh(s,LockModeType.PESSIMISTIC_WRITE);
            boolean used=sources.usage(host,List.of(id)).stream().anyMatch(FundingSourceRepository.Usage::getUsed);
            return state(s,used);
        });
    }
    public boolean belongsToAnotherHost(UUID id,UUID host) {return sources.existsByIdAndHostIdNot(id,host);}
    public List<Bank> banks() {
        return banks.findAllByOrderByBankCodeAsc().stream().map(b->new Bank(b.getBankCode(),b.getName())).toList();
    }
    public boolean bankExists(String code) {return banks.existsById(code);}

    public void insert(UUID id,UUID host,FundingRequests.Create c) {
        var source=FundingEntities.FundingSource.create(id,entities.getReference(Host.class,host),c.name(),c.type(),details(c.bankDetails()));
        entities.persist(source);
        flushAndRefresh(source);
    }
    public void update(UUID host,Source old,String name,Details b) {
        var source=current(host,old);
        var details=details(b);
        if(Objects.equals(source.getName(),name) && Objects.equals(source.getBankDetails(),details)) {
            // PATCH increments the version even when submitted values are unchanged.
            entities.lock(source,LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        } else source.update(name,details);
        flushAndRefresh(source);
    }
    public void status(UUID host,Source old,boolean active) {
        var source=current(host,old);
        source.changeStatus(active);
        flushAndRefresh(source);
    }
    public List<AffectedRoom> affected(UUID host,UUID source) {
        return policies.affected(host,source).stream().map(r->new AffectedRoom(r.getRoomId(),r.getRoomCode(),r.getRoomName(),
                r.getBuildingName(),r.getDefaultRole())).toList();
    }
    private FundingEntities.FundingSource current(UUID host,Source old) {
        var source=sources.findByIdAndHostId(old.id(),host).orElseThrow(FundingFailure::missing);
        if(source.getVersion()!=old.version()) throw FundingFailure.stale();
        return source;
    }
    private void flushAndRefresh(FundingEntities.FundingSource source) {
        entities.flush();
        // Read database-normalized names and trigger-owned history/policy revisions.
        entities.refresh(source);
    }
    private static BankDetails details(Details b) {
        return b==null?null:new BankDetails(b.bankCode(),b.accountNumber(),b.accountHolder());
    }
    private static State state(FundingEntities.FundingSource s,boolean used) {
        var b=s.getBankDetails();
        var details=s.getType()==FundingType.BANK?new Details(b.getBankCode(),b.getAccountNumber(),b.getAccountHolder()):null;
        return new State(new Source(s.getId(),s.getName(),s.getType(),details,s.isActive(),used,s.getVersion(),
                s.getType()==FundingType.BANK&&!used),s.getPolicyVersion());
    }
}
