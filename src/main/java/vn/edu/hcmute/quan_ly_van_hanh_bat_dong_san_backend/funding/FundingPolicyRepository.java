package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import org.springframework.data.jpa.repository.*;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding.FundingEntities.RoomPaymentPolicy;

public interface FundingPolicyRepository extends JpaRepository<RoomPaymentPolicy, UUID> {
    @EntityGraph(attributePaths={"cashDefault", "bankDefault"})
    List<RoomPaymentPolicy> findAllByRoomIdIn(Collection<UUID> roomIds);

    interface Affected {
        UUID getRoomId();
        String getRoomCode();
        String getRoomName();
        String getBuildingName();
        String getDefaultRole();
    }

    @Query("""
        select r.id as roomId,r.code as roomCode,r.name as roomName,b.name as buildingName,
          case when p.cashDefault.id=:source then 'CASH' else 'BANK' end as defaultRole
        from FundingRoomPaymentPolicy p join Room r on r.id=p.roomId
          join r.floor f join f.building b join b.area a
        where p.hostId=:host and a.host.id=:host
          and (p.cashDefault.id=:source or p.bankDefault.id=:source) order by r.id
        """)
    List<Affected> affected(UUID host, UUID source);
}
