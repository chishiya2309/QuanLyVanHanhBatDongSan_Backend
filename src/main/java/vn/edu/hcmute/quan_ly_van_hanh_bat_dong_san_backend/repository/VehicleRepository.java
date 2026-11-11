package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Vehicle;
import java.util.*;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {
    @Query("select v from Vehicle v where v.customer.id=:customerId and v.customer.host.id=:hostId order by cast(v.type as string), v.plateNumber, v.id")
    List<Vehicle> listScoped(@Param("customerId") UUID customerId, @Param("hostId") UUID hostId);
    Optional<Vehicle> findByIdAndCustomerIdAndCustomerHostId(UUID id, UUID customerId, UUID hostId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id=:id and v.customer.id=:customerId and v.customer.host.id=:hostId")
    Optional<Vehicle> lockScoped(@Param("id") UUID id, @Param("customerId") UUID customerId, @Param("hostId") UUID hostId);
}
