package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.test.context.*;
import javax.sql.DataSource;
import java.sql.Connection;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerLookupQuery.Mode.ALL;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver", "uc22.postgres-tests=true"})
class PostgresCustomerLookupIT extends CustomerLookupApiTest {
    @Autowired DataSource dataSource;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }

    @Test void countPageAndRelationshipsUseOneReadOnlyRepeatableReadSnapshot() throws Exception {
        var cookie = login(host("owner")); UUID c = create(cookie, "A"), hostId = hostId(c);
        AtomicBoolean inserted = new AtomicBoolean();
        doAnswer(invocation -> {
            var transactionConnection = DataSourceUtils.getConnection(dataSource);
            assertTrue(transactionConnection.isReadOnly());
            assertEquals(Connection.TRANSACTION_REPEATABLE_READ, transactionConnection.getTransactionIsolation());
            long total = (Long) invocation.callRealMethod();
            if (inserted.compareAndSet(false, true)) {
                try (var independent = dataSource.getConnection(); var statement = independent.prepareStatement(
                        "insert into customers(id,host_id,full_name,version) values(?,?,'B',0)")) {
                    statement.setObject(1, UUID.randomUUID()); statement.setObject(2, hostId); statement.executeUpdate();
                }
            }
            return total;
        }).when(lookupRepository).count(any(), any(), any());
        search(cookie, ALL).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content.length()").value(1));
        search(cookie, ALL).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content.length()").value(2));
    }
}
