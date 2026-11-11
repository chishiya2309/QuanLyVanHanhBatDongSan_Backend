package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.proxy.HibernateProxy;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.VehicleType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.VehicleInfo;

import java.io.StringWriter;

import static org.junit.jupiter.api.Assertions.*;

class ModelMappingTest {
    private static SessionFactory sessionFactory;
    private static final StringWriter schema = new StringWriter();

    @BeforeAll
    static void bootstrapMappingsWithoutDatabase() {
        Configuration configuration = new Configuration()
                .addAnnotatedClasses(
                        Account.class, Host.class, Customer.class, Vehicle.class,
                        Area.class, Building.class, PropertyActivityRecord.class,
                        Floor.class, Room.class, RoomStateRecord.class,
                        Asset.class, AssetPlacement.class, AssetConditionRecord.class,
                        Contract.class, DepositContract.class)
                .setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .setProperty("hibernate.boot.allow_jdbc_metadata_access", "false")
                .setProperty("jakarta.persistence.validation.mode", "none")
                .setProperty("jakarta.persistence.schema-generation.database.action", "none")
                .setProperty("jakarta.persistence.schema-generation.scripts.action", "create");
        configuration.getProperties().put("jakarta.persistence.schema-generation.scripts.create-target", schema);
        sessionFactory = configuration.buildSessionFactory();
    }

    @AfterAll
    static void closeSessionFactory() {
        if (sessionFactory != null) {
            sessionFactory.close();
        }
    }

    @Test
    void bootsAllMappingsAndExportsUniquenessConstraintsWithoutDatabase() {
        assertEquals(15, sessionFactory.getMetamodel().getEntities().size());
        assertTrue(schema.toString().contains("uk_accounts_login_name_norm"));
        assertTrue(schema.toString().contains("uk_hosts_business_email"));
        assertTrue(schema.toString().contains("uk_hosts_business_phone"));
        assertTrue(schema.toString().contains("uk_customers_host_identity"));
        assertTrue(schema.toString().contains("uk_contracts_host_number"));
        assertFalse(schema.toString().toLowerCase().contains("on delete cascade"));
    }

    @Test
    void createsCustomerWithInitializedHibernateHostProxy() {
        Host host = ModelFixtures.host("owner");
        try (Session session = sessionFactory.openSession()) {
            Host proxy = session.getReference(Host.class, host.getId());
            ((HibernateProxy) proxy).getHibernateLazyInitializer().setImplementation(host);

            Customer customer = new Customer(proxy, ModelFixtures.customerInfo("Tenant"));

            assertSame(proxy, customer.getHost());
            assertSame(customer, host.getCustomers().getFirst());
        }
    }

    @Test
    void createsVehicleWithInitializedHibernateCustomerProxy() {
        Customer customer = new Customer(ModelFixtures.host("owner"), ModelFixtures.customerInfo("Tenant"));
        try (Session session = sessionFactory.openSession()) {
            Customer proxy = session.getReference(Customer.class, customer.getId());
            ((HibernateProxy) proxy).getHibernateLazyInitializer().setImplementation(customer);

            Vehicle vehicle = new Vehicle(proxy, new VehicleInfo(null, VehicleType.CAR, "51A-12345", null));

            assertSame(proxy, vehicle.getCustomer());
            assertSame(vehicle, customer.getVehicles().getFirst());
        }
    }

    @Test
    void linksSameAccountThroughProxyAndEntityWithoutChangingItsIdentity() {
        Customer customer = new Customer(ModelFixtures.host("owner"), ModelFixtures.customerInfo("Tenant"));
        Account account = ModelFixtures.account(AccountRole.CUSTOMER, "tenant");
        try (Session session = sessionFactory.openSession()) {
            Account proxy = session.getReference(Account.class, account.getId());
            ((HibernateProxy) proxy).getHibernateLazyInitializer().setImplementation(account);

            customer.linkAccount(proxy);
            customer.linkAccount(account);

            assertSame(account, customer.getAccount());
            assertSame(customer, account.getCustomerProfile());
        }
    }
}
