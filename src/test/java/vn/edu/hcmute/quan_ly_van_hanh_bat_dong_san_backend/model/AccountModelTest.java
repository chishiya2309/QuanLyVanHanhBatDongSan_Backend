package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.VehicleType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.BrandInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PasswordChange;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PasswordReset;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ProfileInfo;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Registration;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VehicleInfo;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccountModelTest {
    static Stream<Arguments> profileIds() {
        UUID id = UUID.randomUUID();
        return Stream.of(
                Arguments.of(id, id, true),
                Arguments.of(id, UUID.randomUUID(), false),
                Arguments.of(null, id, false),
                Arguments.of(id, null, false),
                Arguments.of(null, null, true)
        );
    }

    @ParameterizedTest
    @MethodSource("profileIds")
    void comparesProfileIdsWithoutDereferencingNull(UUID currentId, UUID nextId, boolean accepted) {
        Account hostAccount = ModelFixtures.account(AccountRole.HOST, "owner");
        Host currentHost = mock(Host.class);
        Host nextHost = mock(Host.class);
        when(currentHost.getId()).thenReturn(currentId);
        when(nextHost.getId()).thenReturn(nextId);
        hostAccount.attachHost(currentHost);

        Account customerAccount = ModelFixtures.account(AccountRole.CUSTOMER, "tenant");
        Customer currentCustomer = mock(Customer.class);
        Customer nextCustomer = mock(Customer.class);
        when(currentCustomer.getId()).thenReturn(currentId);
        when(nextCustomer.getId()).thenReturn(nextId);
        customerAccount.attachCustomer(currentCustomer);

        if (accepted) {
            assertDoesNotThrow(() -> hostAccount.attachHost(nextHost));
            assertDoesNotThrow(() -> customerAccount.attachCustomer(nextCustomer));
        } else {
            assertThrows(IllegalStateException.class, () -> hostAccount.attachHost(nextHost));
            assertThrows(IllegalStateException.class, () -> customerAccount.attachCustomer(nextCustomer));
        }
        assertSame(accepted ? nextHost : currentHost, hostAccount.getHostProfile());
        assertSame(accepted ? nextCustomer : currentCustomer, customerAccount.getCustomerProfile());
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void normalizesLoginNameIndependentlyOfDefaultLocale() {
        Locale originalLocale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            Account account = ModelFixtures.account(AccountRole.ADMIN, "  IHost  ");
            assertEquals("IHost", account.getLoginName());
            assertEquals("ihost", account.getLoginNameNorm());
        } finally {
            Locale.setDefault(originalLocale);
        }
    }

    @Test
    void lockingPreservesHostProfileCustomersAndVehicles() {
        Host host = ModelFixtures.host("owner");
        Account account = host.getAccount();
        Customer customer = new Customer(host, ModelFixtures.customerInfo("Tenant"));
        Vehicle vehicle = new Vehicle(customer, new VehicleInfo(null, VehicleType.CAR, "51A-12345", null));

        account.lock();
        account.lock();

        assertAll(
                () -> assertFalse(account.canLogin()),
                () -> assertEquals(AccountStatus.LOCKED, account.getStatus()),
                () -> assertSame(host, account.getHostProfile()),
                () -> assertEquals(1, host.getCustomers().size()),
                () -> assertSame(vehicle, customer.getVehicles().getFirst())
        );
        account.unlock();
        assertTrue(account.canLogin());
        assertEquals(AccountStatus.ACTIVE, account.getStatus());
    }

    @Test
    void profileReplacementKeepsAccountIdentityAndClearsOptionalFields() {
        Account account = new Account("owner", "encoded-test-hash", AccountRole.ADMIN,
                new ProfileInfo("Old Name", "0901234567", "old@example.com", "Old Address", "old.png"));
        UUID id = account.getId();
        Instant createdAt = account.getCreatedAt();

        account.updateProfile(new ProfileInfo(" New Name ", null, "new@example.com", null, null));

        assertAll(
                () -> assertEquals(id, account.getId()),
                () -> assertEquals(createdAt, account.getCreatedAt()),
                () -> assertEquals("owner", account.getLoginName()),
                () -> assertEquals(AccountRole.ADMIN, account.getRole())
        );
    }

    @Test
    void rejectedProfileReplacementDoesNotPartiallyChangeAccount() {
        Account account = ModelFixtures.account(AccountRole.ADMIN, "admin");

        assertThrows(IllegalArgumentException.class,
                () -> account.updateProfile(new ProfileInfo("Changed", null, "  ", null, null)));
    }

    @Test
    void changesOnlyThePasswordHash() {
        Account account = ModelFixtures.account(AccountRole.ADMIN, "admin");
        UUID id = account.getId();
        account.changePassword("new-encoded-hash");
        assertEquals("new-encoded-hash", account.getPasswordHash());
        assertEquals(id, account.getId());
        assertFalse(account.toString().contains("new-encoded-hash"));
    }

    @Test
    void rejectsBlankPasswordHashWithoutChangingStoredHash() {
        Account account = ModelFixtures.account(AccountRole.ADMIN, "admin");
        assertThrows(IllegalArgumentException.class, () -> account.changePassword("  "));
        assertEquals("encoded-test-hash", account.getPasswordHash());
    }

    @Test
    void rejectsBlankLoginName() {
        assertThrows(IllegalArgumentException.class,
                () -> ModelFixtures.account(AccountRole.ADMIN, "  "));
    }

    @ParameterizedTest
    @EnumSource(value = AccountRole.class, names = {"ADMIN", "CUSTOMER"})
    void rejectsHostProfileForOtherRoles(AccountRole role) {
        Account account = ModelFixtures.account(role, "wrong-role");
        assertThrows(IllegalArgumentException.class,
                () -> new Host(account, new BrandInfo("Business", null, null, null, null)));
        assertNull(account.getHostProfile());
    }

    @ParameterizedTest
    @EnumSource(value = AccountRole.class, names = {"ADMIN", "HOST"})
    void rejectsCustomerProfileForOtherRoles(AccountRole role) {
        Customer customer = new Customer(ModelFixtures.host("owner"), ModelFixtures.customerInfo("Tenant"));
        Account account = ModelFixtures.account(role, "wrong-role");
        assertThrows(IllegalArgumentException.class, () -> customer.linkAccount(account));
        assertNull(customer.getAccount());
        assertNull(account.getCustomerProfile());
    }

    @Test
    void rejectsSecondHostProfileWithoutReplacingFirst() {
        Host first = ModelFixtures.host("owner");
        assertThrows(IllegalStateException.class,
                () -> new Host(first.getAccount(), new BrandInfo("Other", null, null, null, null)));
        assertSame(first, first.getAccount().getHostProfile());
    }

    @Test
    void updatingBrandKeepsHostAccountAndCustomers() {
        Host host = ModelFixtures.host("owner");
        Customer customer = new Customer(host, ModelFixtures.customerInfo("Tenant"));
        UUID id = host.getId();
        Account account = host.getAccount();

        host.updateBrand(new BrandInfo(" New Business ", "Office", "0901234567",
                "business@example.com", "logo.png"));

        assertEquals("New Business", host.getBusinessName());
        assertEquals("Office", host.getOfficeAddress());
        assertEquals("0901234567", host.getBusinessPhone());
        assertEquals("business@example.com", host.getBusinessEmail());
        assertEquals("logo.png", host.getLogoUrl());
        assertEquals(id, host.getId());
        assertSame(account, host.getAccount());
        assertSame(customer, host.getCustomers().getFirst());

        host.updateBrand(new BrandInfo("Business", null, null, null, null));
        assertNull(host.getOfficeAddress());
        assertNull(host.getBusinessPhone());
        assertNull(host.getBusinessEmail());
        assertNull(host.getLogoUrl());
    }

    @Test
    void addingCustomerHandlesNullHostAndCustomerIds() {
        Host host = ModelFixtures.host("owner");
        Host otherHost = mock(Host.class);
        Customer customer = mock(Customer.class);
        when(customer.getHost()).thenReturn(otherHost);

        assertThrows(IllegalArgumentException.class, () -> host.addCustomer(customer));
        assertTrue(host.getCustomers().isEmpty());

        when(otherHost.getId()).thenReturn(host.getId());
        assertDoesNotThrow(() -> host.addCustomer(customer));
        assertDoesNotThrow(() -> host.addCustomer(customer));
        assertEquals(1, host.getCustomers().size());
        assertSame(customer, host.getCustomers().getFirst());
    }

    @Test
    void commandToStringRedactsPasswordsAndResetTokens() {
        String secret = "example-password-secret";
        Registration registration = new Registration("tenant", secret, "Tenant", "tenant@example.com", null);
        PasswordChange change = new PasswordChange(secret, secret);
        PasswordReset reset = new PasswordReset("example-reset-token", secret);

        assertFalse(registration.toString().contains(secret));
        assertFalse(change.toString().contains(secret));
        assertFalse(reset.toString().contains(secret));
        assertFalse(reset.toString().contains("example-reset-token"));
    }
}
