package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStateRecord;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RoomStateRecordRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomStateSyncService;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class RoomStateSyncServiceImpl implements RoomStateSyncService {

    private final RoomStateRecordRepository roomStateRecordRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public RoomStateRecord syncRoomState(Room room, RoomStatus fromStatus, RoomStatus toStatus, String reason, Account actor) {
        log.info("Đồng bộ trạng thái phòng roomId={} (code={}): {} -> {}, lý do: '{}'",
                room.getId(), room.getCode(), fromStatus, toStatus, reason);

        RoomStateRecord record = RoomStateRecord.builder()
                .room(room)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .changedAt(Instant.now())
                .reason(reason)
                .actorAccount(actor)
                .build();

        return roomStateRecordRepository.save(record);
    }
}

