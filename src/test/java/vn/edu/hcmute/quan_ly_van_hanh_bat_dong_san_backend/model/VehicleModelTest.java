package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.VehicleType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VehicleInfo;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VehicleModelTest {
    private final Customer customer = new Customer(ModelFixtures.host("owner"), ModelFixtures.customerInfo("Tenant"));

    @Test
    void creationSynchronizesOwnerAndPreventsExternalCollectionChanges() {
        Vehicle vehicle = new Vehicle(customer, new VehicleInfo(null, VehicleType.CAR, "51A-12345", null));
        assertSame(customer, vehicle.getCustomer());
        assertSame(vehicle, customer.getVehicles().getFirst());
        assertThrows(UnsupportedOperationException.class, () -> customer.getVehicles().clear());
    }

    @Test
    void updateKeepsIdentityAndOwnerAndClearsNote() {
        Vehicle vehicle = new Vehicle(customer, new VehicleInfo(null, VehicleType.CAR, "51A-12345", "Old note"));
        UUID id = vehicle.getId();

        vehicle.update(new VehicleInfo(id, VehicleType.MOTORBIKE, " 59A-12345 ", null));

        assertEquals(id, vehicle.getId());
        assertSame(customer, vehicle.getCustomer());
        assertEquals(VehicleType.MOTORBIKE, vehicle.getType());
        assertEquals("59A-12345", vehicle.getPlateNumber());
        assertNull(vehicle.getNote());
        assertEquals(1, customer.getVehicles().size());
    }

    @Test
    void rejectsUpdateForAnotherVehicleId() {
        Vehicle vehicle = new Vehicle(customer, new VehicleInfo(null, VehicleType.CAR, "51A-12345", null));
        assertThrows(IllegalArgumentException.class,
                () -> vehicle.update(new VehicleInfo(UUID.randomUUID(), VehicleType.MOTORBIKE, "59A-12345", null)));
        assertEquals(VehicleType.CAR, vehicle.getType());
        assertEquals("51A-12345", vehicle.getPlateNumber());
    }

    @Test
    void rejectsExistingIdWhenCreatingVehicle() {
        assertThrows(IllegalArgumentException.class,
                () -> new Vehicle(customer, new VehicleInfo(UUID.randomUUID(), VehicleType.CAR, "51A-12345", null)));
        assertTrue(customer.getVehicles().isEmpty());
    }

    @Test
    void rejectedBlankPlateUpdateDoesNotChangeVehicleType() {
        Vehicle vehicle = new Vehicle(customer, new VehicleInfo(null, VehicleType.CAR, "51A-12345", null));
        assertThrows(IllegalArgumentException.class,
                () -> vehicle.update(new VehicleInfo(null, VehicleType.MOTORBIKE, " ", null)));
        assertEquals(VehicleType.CAR, vehicle.getType());
        assertEquals("51A-12345", vehicle.getPlateNumber());
    }

    @Test
    void rejectsVehicleWithoutTypeOrOwner() {
        assertThrows(NullPointerException.class,
                () -> new Vehicle(customer, new VehicleInfo(null, null, "51A-12345", null)));
        assertThrows(NullPointerException.class,
                () -> new Vehicle(null, new VehicleInfo(null, VehicleType.CAR, "51A-12345", null)));
        assertTrue(customer.getVehicles().isEmpty());
    }
}
