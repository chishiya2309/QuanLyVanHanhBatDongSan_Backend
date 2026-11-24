package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.*;
import java.util.*;

/** Required integration boundary for future period and invoice writers; never opens a transaction itself. */
@Component @RequiredArgsConstructor
public class PeriodWriteGuard {
    private final MeterRepository repo;
    private final MeterAccess access;
    @Transactional(propagation=Propagation.MANDATORY)
    public void lock(Collection<UUID> ids) {
        var actor=access.require();
        var own=repo.periods(actor.hostId()).stream().map(MeterDtos.Period::id).collect(java.util.stream.Collectors.toSet());
        if(ids==null || !own.containsAll(ids)) throw MeterFailure.missing();
        repo.lockPeriods(ids);
    }
}
