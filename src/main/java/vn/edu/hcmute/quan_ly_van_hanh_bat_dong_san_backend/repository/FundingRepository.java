package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import java.util.*;
import java.util.stream.Collectors;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.BankDetails;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;

@Repository
@RequiredArgsConstructor
public class FundingRepository {
    private final EntityManager entities;
    private final FundingSourceRepository sources;
    private final SupportedBankRepository banks;
    private final FundingPolicyRepository policies;

    public record State(FundingSource source, boolean used) {}

    public List<State> list(UUID host,FundingType type,Boolean active) {
        var found=sources.list(host,type,active);
        if(found.isEmpty()) return List.of();
        var usage=sources.usage(host,found.stream().map(FundingSource::getId).toList())
                .stream().collect(Collectors.toMap(FundingSourceRepository.Usage::getId,FundingSourceRepository.Usage::getUsed));
        return found.stream().map(s->new State(s, usage.getOrDefault(s.getId(), false))).toList();
    }
    public Optional<State> find(UUID host,UUID id,boolean lock) {
        var found=lock?sources.lock(host,id):sources.findByIdAndHostId(id,host);
        return found.map(s->{
            // Read again after a lock wait, even if this entity was already managed.
            if(lock) entities.refresh(s,LockModeType.PESSIMISTIC_WRITE);
            boolean used=sources.usage(host,List.of(id)).stream().anyMatch(FundingSourceRepository.Usage::getUsed);
            return new State(s, used);
        });
    }
    public boolean belongsToAnotherHost(UUID id,UUID host) {return sources.existsByIdAndHostIdNot(id,host);}
    public List<SupportedBankRepository.Summary> banks() {
        return banks.findAllByOrderByBankCodeAsc();
    }
    public boolean bankExists(String code) {return banks.existsById(code);}

    public void insert(UUID id,UUID host,String name, FundingType type, BankDetails details) {
        var source=FundingSource.create(id,entities.getReference(Host.class,host),name,type,details);
        entities.persist(source);
        flushAndRefresh(source);
    }
    public void update(UUID host,UUID id, long version, String name, BankDetails details) {
        var source=current(host,id,version);
        if(Objects.equals(source.getName(),name) && Objects.equals(source.getBankDetails(),details)) {
            // PATCH increments the version even when submitted values are unchanged.
            entities.lock(source,LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        } else source.update(name,details);
        flushAndRefresh(source);
    }
    public void status(UUID host,UUID id, long version, boolean active) {
        var source=current(host,id,version);
        source.changeStatus(active);
        flushAndRefresh(source);
    }
    public List<FundingPolicyRepository.Affected> affected(UUID host,UUID source) {
        return policies.affected(host,source);
    }
    private FundingSource current(UUID host, UUID id, long version) {
        var source=sources.findByIdAndHostId(id,host).orElseThrow(FundingFailure::missing);
        if(source.getVersion()!=version) throw FundingFailure.stale();
        return source;
    }
    private void flushAndRefresh(FundingSource source) {
        entities.flush();
        // Read database-normalized names and trigger-owned history/policy revisions.
        entities.refresh(source);
    }
}
