package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PaymentPolicyFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomPaymentPolicy;

@Repository
@RequiredArgsConstructor
@Slf4j
public class PaymentPolicyStore {
    private final RoomRepository rooms;
    private final FundingPolicyRepository policies;
    private final FundingSourceRepository sources;
    private final EntityManager entities;

    public Room room(UUID host, UUID id, boolean lock) {
        var room = (lock ? rooms.lockPaymentPolicyRoom(id, host) : rooms.findByIdAndHostIdWithHierarchy(id, host))
                .orElseThrow(() -> {
                    log.warn("Payment policy room access denied or missing: hostId={}, roomId={}", host, id);
                    return PaymentPolicyFailure.missingRoom();
                });
        if (lock) entities.refresh(room, LockModeType.PESSIMISTIC_WRITE);
        return room;
    }
    public List<Room> targets(UUID host, UUID building, UUID source) {
        return rooms.findPaymentPolicyTargets(host, building, source);
    }
    public RoomPaymentPolicy policy(UUID room, boolean refresh) {
        var policy = policies.findById(room).orElse(null);
        if (policy != null && refresh) entities.refresh(policy, LockModeType.PESSIMISTIC_WRITE);
        return policy;
    }
    public Map<UUID, RoomPaymentPolicy> policies(Collection<UUID> ids) {
        var result = new HashMap<UUID, RoomPaymentPolicy>();
        if (!ids.isEmpty()) policies.findAllByRoomIdIn(ids).forEach(p -> result.put(p.getRoomId(), p));
        return result;
    }
    public Map<UUID, FundingSource> lockSources(UUID host, Collection<UUID> ids) {
        var result = new HashMap<UUID, FundingSource>();
        // String order matches PostgreSQL's unsigned UUID order, unlike UUID.compareTo.
        for (UUID id : ids.stream().filter(Objects::nonNull).distinct().sorted(Comparator.comparing(UUID::toString)).toList()) {
            sources.lock(host, id).ifPresent(source -> {
                entities.refresh(source, LockModeType.PESSIMISTIC_WRITE);
                result.put(id, source);
            });
        }
        return result;
    }
    public void save(RoomPaymentPolicy policy, boolean isNew) {
        if (isNew) entities.persist(policy);
        entities.flush();
    }
    public static List<UUID> sourceIds(RoomPaymentPolicy policy) {
        var ids = new ArrayList<UUID>();
        if (policy != null) {
            if (policy.getCashDefault() != null) ids.add(policy.getCashDefault().getId());
            if (policy.getBankDefault() != null) ids.add(policy.getBankDefault().getId());
        }
        return ids;
    }
}
