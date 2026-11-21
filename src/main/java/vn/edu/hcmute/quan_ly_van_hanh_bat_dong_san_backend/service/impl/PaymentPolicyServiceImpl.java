package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentPolicyService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentPolicyValidation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FundingDtos;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PaymentPolicyFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentPolicyRequests;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentPolicyStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomPaymentPolicy;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentPolicyDtos.*;

@Service @RequiredArgsConstructor
public class PaymentPolicyServiceImpl implements PaymentPolicyService {
    private final FundingAccess access;
    private final PaymentPolicyValidation validation;
    private final PaymentPolicyStore store;

    @Transactional(readOnly=true)
    @Override
    public RoomPolicy get(UUID roomId) {
        var room = store.room(access.requireHost(), roomId, false);
        return response(room, store.policy(roomId, false));
    }
    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    @Override
    public List<RoomPolicy> applicable(UUID sourceRoomId) {
        var host = access.requireHost();
        var source = store.room(host, sourceRoomId, false);
        var rooms = store.targets(host, building(source), sourceRoomId);
        var policies = store.policies(rooms.stream().map(Room::getId).toList());
        return rooms.stream().map(r -> response(r, policies.get(r.getId()))).toList();
    }
    @Transactional(rollbackFor=Exception.class, isolation=Isolation.READ_COMMITTED)
    @Override
    public RoomPolicy save(UUID roomId, PaymentPolicyRequests.Save request) {
        var host = access.requireHost();
        var room = store.room(host, roomId, true);
        var policy = store.policy(roomId, true);
        if (policy == null ? request.version() != null : !Objects.equals(request.version(), policy.getVersion()))
            throw PaymentPolicyFailure.stale();
        validation.methods(request.allowCash(), request.allowTransfer());
        var ids = PaymentPolicyStore.sourceIds(policy);
        ids.add(request.cashDefaultId()); ids.add(request.bankDefaultId());
        var sources = store.lockSources(host, ids);
        var cash = validation.source(sources, request.cashDefaultId(), FundingType.CASH, request.allowCash());
        var bank = validation.source(sources, request.bankDefaultId(), FundingType.BANK, request.allowTransfer());
        boolean isNew = policy == null;
        if (isNew) policy = RoomPaymentPolicy.create(roomId, host);
        policy.configure(request.allowCash(), request.allowTransfer(), cash, bank);
        store.save(policy, isNew);
        return response(room, policy);
    }
    @Transactional(rollbackFor=Exception.class, isolation=Isolation.READ_COMMITTED)
    @Override
    public Application apply(UUID sourceRoomId, PaymentPolicyRequests.Apply request) {
        var host = access.requireHost();
        var sourceRoom = store.room(host, sourceRoomId, false);
        var targetIds = request.applyToAll()
                ? store.targets(host, building(sourceRoom), sourceRoomId).stream().map(Room::getId).toList() : request.roomIds();
        if (targetIds.contains(sourceRoomId)) throw PaymentPolicyFailure.invalid("roomIds", "Không được chọn phòng mẫu làm phòng đích.");
        var rooms = lockRooms(host, sourceRoomId, targetIds);
        sourceRoom = rooms.get(sourceRoomId);
        for (UUID id : targetIds) if (!building(rooms.get(id)).equals(building(sourceRoom)))
            throw PaymentPolicyFailure.invalid("roomIds", "Tất cả phòng đích phải cùng tòa nhà với phòng mẫu.");
        var template = store.policy(sourceRoomId, true);
        validation.configured(template);
        if (!Objects.equals(request.sourcePolicyVersion(), template.getVersion())) throw PaymentPolicyFailure.stale();
        var policies = new LinkedHashMap<UUID, RoomPaymentPolicy>();
        var sourceIds = PaymentPolicyStore.sourceIds(template);
        for (UUID id : rooms.keySet()) if (!id.equals(sourceRoomId)) {
            var policy = store.policy(id, true);
            policies.put(id, policy); sourceIds.addAll(PaymentPolicyStore.sourceIds(policy));
        }
        var sources = store.lockSources(host, sourceIds);
        var cash = validation.source(sources, id(template.getCashDefault()), FundingType.CASH, template.isAllowCash());
        var bank = validation.source(sources, id(template.getBankDefault()), FundingType.BANK, template.isAllowTransfer());
        for (var entry : policies.entrySet()) {
            boolean isNew = entry.getValue() == null;
            var policy = isNew ? RoomPaymentPolicy.create(entry.getKey(), host) : entry.getValue();
            policy.configure(template.isAllowCash(), template.isAllowTransfer(), cash, bank);
            store.save(policy, isNew);
        }
        var applied = policies.keySet().stream().map(rooms::get)
                .map(r -> new AppliedRoom(r.getId(), r.getCode(), r.getName())).toList();
        return new Application(applied.size(), applied);
    }
    private Map<UUID, Room> lockRooms(UUID host, UUID source, List<UUID> targets) {
        var ids = new TreeSet<UUID>(Comparator.comparing(UUID::toString));
        ids.add(source); ids.addAll(targets);
        var rooms = new LinkedHashMap<UUID, Room>();
        for (UUID id : ids) rooms.put(id, store.room(host, id, true));
        return rooms;
    }
    static UUID id(FundingSource source) { return source == null ? null : source.getId(); }
    private static UUID building(Room room) { return room.getFloor().getBuilding().getId(); }
    private static RoomPolicy response(Room room, RoomPaymentPolicy policy) {
        var building = room.getFloor().getBuilding();
        var configuration = policy == null ? null : new Policy(policy.isAllowCash(), policy.isAllowTransfer(),
                source(policy.getCashDefault()), source(policy.getBankDefault()));
        return new RoomPolicy(room.getId(), room.getCode(), room.getName(), building.getId(), building.getName(),
                policy != null, configuration, policy == null ? null : policy.getVersion());
    }
    private static Source source(FundingSource source) {
        if (source == null) return null;
        var bank = source.getBankDetails();
        return new Source(source.getId(), source.getName(), source.getType(), source.isActive(), bank == null ? null :
                new FundingDtos.Details(bank.getBankCode(), bank.getAccountNumber(), bank.getAccountHolder()));
    }
}
