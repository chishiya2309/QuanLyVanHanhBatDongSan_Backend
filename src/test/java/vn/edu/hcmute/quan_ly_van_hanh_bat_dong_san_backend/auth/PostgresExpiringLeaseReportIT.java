package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver"})
class PostgresExpiringLeaseReportIT extends ExpiringLeaseReportApiTest {
    private static PostgreSQLContainer postgres;
    @Autowired EntityManagerFactory entityManagerFactory;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("UC70_TEST_JDBC_URL");
        if (url == null || url.isBlank()) {
            postgres = new PostgreSQLContainer("postgres:18-alpine");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        } else {
            if (!url.matches("jdbc:postgresql://[^/]+/uc70_test(?:_[A-Za-z0-9]+)?")) {
                throw new IllegalArgumentException("Use a dedicated uc70_test PostgreSQL database.");
            }
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv("UC70_TEST_DB_USER"));
            registry.add("spring.datasource.password", () -> System.getenv("UC70_TEST_DB_PASSWORD"));
        }
    }

    @AfterAll
    static void stopContainer() {
        if (postgres != null) {
            postgres.stop();
        }
    }

    @Test
    void measuresReportWithThreeThousandLeasesIncludingOneThousandOverdue() throws Exception {
        var owner = host();
        var building = building(owner.id());
        var stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        try {
            mvc.perform(get(EXPIRING).cookie(owner.cookie())).andExpect(status().isOk());
            long beforeEmpty = stats.getPrepareStatementCount();
            mvc.perform(get(EXPIRING).cookie(owner.cookie())).andExpect(status().isOk());
            long emptyStatements = stats.getPrepareStatementCount() - beforeEmpty;

            seedBenchmark(owner, building);
            jdbc.execute("ANALYZE");
            measureBenchmark(owner, stats, emptyStatements);
        } finally {
            stats.setStatisticsEnabled(false);
        }
    }

    private void seedBenchmark(Owner owner, BuildingFixture building) {
        jdbc.update("""
                with fixtures as materialized (
                    select gen_random_uuid() as room, gen_random_uuid() as customer,
                           gen_random_uuid() as contract, date '2026-10-21' + (n % 3 - 1) as expiry
                    from generate_series(1, 3000) n
                ), rooms_inserted as (
                    insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at)
                    select room,?,room::text,'Room',20,100,0,false,now(),now() from fixtures returning id
                ), customers_inserted as (
                    insert into customers(id,full_name,host_id,version)
                    select customer,'Test customer',?,0 from fixtures returning id
                ), contracts_inserted as (
                    insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at)
                    select contract,?,customer,contract::text,'RENTAL',now(),now()
                    from fixtures join customers_inserted on id=customer returning id
                ), rentals_inserted as (
                    insert into rental_contracts(id,start_date,end_date,deposit_required,cycle_months,billing_anchor,status)
                    select contract,date '2026-10-01',expiry,0,1,1,'ACTIVE'
                    from fixtures join contracts_inserted on id=contract returning id
                )
                insert into room_tenancies(id,rental_contract_id,room_id,from_date,to_date,rent,created_at,updated_at)
                select gen_random_uuid(),contract,room,date '2026-10-01',expiry,100,now(),now()
                from fixtures join rooms_inserted on rooms_inserted.id=room
                join rentals_inserted on rentals_inserted.id=contract
                """, building.floor(), owner.id(), owner.id());
    }

    private void measureBenchmark(Owner owner, Statistics stats, long emptyStatements) throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(get(EXPIRING).cookie(owner.cookie())).andExpect(status().isOk());
        }
        long[] times = new long[5];
        long[] statements = new long[times.length];
        for (int i = 0; i < times.length; i++) {
            long prior = stats.getPrepareStatementCount();
            long start = System.nanoTime();
            var response = mvc.perform(get(EXPIRING).cookie(owner.cookie()));
            times[i] = (System.nanoTime() - start) / 1_000_000;
            statements[i] = stats.getPrepareStatementCount() - prior;
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.kpi.expiringContracts").value(2000))
                    .andExpect(jsonPath("$.data.kpi.overdueContracts").value(1000));
        }
        System.out.println("UC70 PostgreSQL MockMvc latency ms " + Arrays.toString(times)
                + "; prepared statements " + Arrays.toString(statements)
                + " with " + emptyStatements + " for an empty report");
        assertTrue(Arrays.stream(times).max().orElseThrow() <= 1500, Arrays.toString(times));
        assertTrue(Arrays.stream(statements).allMatch(count -> count == emptyStatements),
                Arrays.toString(statements));
    }
}
