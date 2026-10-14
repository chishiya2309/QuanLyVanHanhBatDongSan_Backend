package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.VehicleType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VehicleInfo;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CustomerModelTest {
    @Test
    void createsCustomerWithoutAnAccountAndSynchronizesHost() {
        Host host = ModelFixtures.host("owner");
        Customer customer = new Customer(host, ModelFixtures.customerInfo("Tenant"));

        assertNull(customer.getAccount());
        assertSame(host, customer.getHost());
        assertSame(customer, host.getCustomers().getFirst());
        assertThrows(UnsupportedOperationException.class, () -> host.getCustomers().clear());
    }

    @Test
    void provisionLinksExistingCustomerInBothDirectionsAndIsIdempotent() {
        Host host = ModelFixtures.host("owner");
        Customer customer = new Customer(host, ModelFixtures.customerInfo("Tenant"));
        UUID id = customer.getId();
        Account account = ModelFixtures.account(AccountRole.CUSTOMER, "tenant");

        customer.linkAccount(account);
        customer.linkAccount(account);

        assertEquals(id, customer.getId());
        assertSame(account, customer.getAccount());
        assertSame(customer, account.getCustomerProfile());
        assertEquals(1, host.getCustomers().size());
    }

    @Test
    void preventsOneAccountFromBeingLinkedToTwoCustomers() {
        Host host = ModelFixtures.host("owner");
        Customer first = new Customer(host, ModelFixtures.customerInfo("First"));
        Customer second = new Customer(host, ModelFixtures.customerInfo("Second"));
        Account account = ModelFixtures.account(AccountRole.CUSTOMER, "tenant");
        first.linkAccount(account);

        assertThrows(IllegalStateException.class, () -> second.linkAccount(account));
        assertSame(first, account.getCustomerProfile());
        assertSame(account, first.getAccount());
        assertNull(second.getAccount());
    }

    @Test
    void preventsReplacingAnExistingCustomerAccount() {
        Customer customer = new Customer(ModelFixtures.host("owner"), ModelFixtures.customerInfo("Tenant"));
        Account original = ModelFixtures.account(AccountRole.CUSTOMER, "original");
        Account replacement = ModelFixtures.account(AccountRole.CUSTOMER, "replacement");
        customer.linkAccount(original);

        assertThrows(IllegalStateException.class, () -> customer.linkAccount(replacement));
        assertSame(original, customer.getAccount());
        assertNull(replacement.getCustomerProfile());
    }

    @Test
    void lockingCustomerAccountPreservesProfileAndVehicle() {
        Customer customer = new Customer(ModelFixtures.host("owner"), ModelFixtures.customerInfo("Tenant"));
        Vehicle vehicle = new Vehicle(customer, new VehicleInfo(null, VehicleType.CAR, "51A-12345", null));
        Account account = ModelFixtures.account(AccountRole.CUSTOMER, "tenant");
        customer.linkAccount(account);

        account.lock();

        assertFalse(account.canLogin());
        assertSame(customer, account.getCustomerProfile());
        assertSame(account, customer.getAccount());
        assertSame(vehicle, customer.getVehicles().getFirst());
    }

    @Test
    void normalizesIdentityNumberAndKeepsItsType() {
        CustomerInfo info = new CustomerInfo("Tenant", null, null, IdentityType.PASSPORT,
                "  ab123456  ", null, null, null);
        Customer customer = new Customer(ModelFixtures.host("owner"), info);
        assertEquals("AB123456", customer.getIdentityNo());
        assertEquals(IdentityType.PASSPORT, customer.getIdentityType());
    }

    @Test
    void rejectsIdentityTypeWithoutNumber() {
        CustomerInfo info = new CustomerInfo("Tenant", null, null, IdentityType.CCCD, "  ", null, null, null);
        Host host = ModelFixtures.host("owner");
        assertThrows(IllegalArgumentException.class, () -> new Customer(host, info));
        assertTrue(host.getCustomers().isEmpty());
    }

    @Test
    void rejectsIdentityNumberWithoutType() {
        CustomerInfo info = new CustomerInfo("Tenant", null, null, null, "123456", null, null, null);
        assertThrows(IllegalArgumentException.class, () -> new Customer(ModelFixtures.host("owner"), info));
    }

    @Test
    void rejectsIncompleteIdentityUpdateWithoutPartiallyChangingProfile() {
        Customer customer = new Customer(ModelFixtures.host("owner"), new CustomerInfo("Original", null, null,
                IdentityType.PASSPORT, "AB123456", null, null, null));

        assertThrows(IllegalArgumentException.class,
                () -> customer.update(new CustomerInfo("Changed", null, null, IdentityType.CCCD,
                        null, null, null, null)));

        assertEquals("Original", customer.getFullName());
        assertEquals(IdentityType.PASSPORT, customer.getIdentityType());
        assertEquals("AB123456", customer.getIdentityNo());
    }

    @Test
    void profileReplacementClearsOptionalFieldsAndPreservesOwnership() {
        Host host = ModelFixtures.host("owner");
        Customer customer = new Customer(host, new CustomerInfo("Original", "0901234567", "tenant@example.com",
                IdentityType.CCCD, "123456789012", LocalDate.of(2000, 1, 1), "Address", "Note"));
        Account account = ModelFixtures.account(AccountRole.CUSTOMER, "tenant");
        customer.linkAccount(account);
        Vehicle vehicle = new Vehicle(customer, new VehicleInfo(null, VehicleType.CAR, "51A-12345", null));
        UUID id = customer.getId();

        customer.update(ModelFixtures.customerInfo("Updated"));

        assertAll(
                () -> assertEquals(id, customer.getId()),
                () -> assertEquals("Updated", customer.getFullName()),
                () -> assertSame(host, customer.getHost()),
                () -> assertSame(account, customer.getAccount()),
                () -> assertSame(vehicle, customer.getVehicles().getFirst()),
                () -> assertNull(customer.getPhone()),
                () -> assertNull(customer.getEmail()),
                () -> assertNull(customer.getIdentityType()),
                () -> assertNull(customer.getIdentityNo()),
                () -> assertNull(customer.getBirthDate()),
                () -> assertNull(customer.getAddress()),
                () -> assertNull(customer.getNote())
        );
    }

    @Test
    void allowsSharedCustomerContactDetailsWithinAndAcrossHosts() {
        Host firstHost = ModelFixtures.host("first-owner");
        Host secondHost = ModelFixtures.host("second-owner");
        CustomerInfo shared = new CustomerInfo("Tenant", "0901234567", "shared@example.com",
                null, null, null, null, null);
        Customer first = new Customer(firstHost, shared);
        Customer second = new Customer(firstHost, shared);
        Customer third = new Customer(secondHost, shared);

        assertNotEquals(first.getId(), second.getId());
        assertEquals(first.getEmail(), third.getEmail());
        assertEquals(first.getPhone(), third.getPhone());
        assertEquals(2, firstHost.getCustomers().size());
        assertEquals(1, secondHost.getCustomers().size());
    }
}
