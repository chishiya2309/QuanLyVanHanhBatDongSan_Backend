package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver"})
class PostgresOccupancyReportIT extends OccupancyReportApiTest {

    private static PostgreSQLContainer postgres;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("UC69_TEST_JDBC_URL");
        if (url == null || url.isBlank()) {
            postgres = new PostgreSQLContainer("postgres:18-alpine");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        } else {
            if (!url.matches("jdbc:postgresql://[^/]+/uc69_test(?:_[A-Za-z0-9]+)?")) {
                throw new IllegalArgumentException("Use a dedicated uc69_test PostgreSQL database.");
            }
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv("UC69_TEST_DB_USER"));
            registry.add("spring.datasource.password", () -> System.getenv("UC69_TEST_DB_PASSWORD"));
        }
    }

    @AfterAll
    static void stopContainer() {
        if (postgres != null) {
            postgres.stop();
        }
    }

    @Test
    void servesFiftyBuildingsAndTwoThousandRoomsWithinTheTarget() throws Exception {
        var owner = host();
        var rooms = new ArrayList<Object[]>();
        var states = new ArrayList<Object[]>();
        for (int buildingIndex = 0; buildingIndex < 50; buildingIndex++) {
            var building = building(owner.id());
            for (int roomIndex = 0; roomIndex < 40; roomIndex++) {
                UUID id = UUID.randomUUID();
                rooms.add(new Object[]{id, building.floor(), id.toString(), 2_500_000, roomIndex == 0});
                if (roomIndex != 0) {
                    states.add(new Object[]{UUID.randomUUID(), id, java.sql.Timestamp.from(clock.instant().minusSeconds(86400))});
                }
            }
        }
        jdbc.batchUpdate("""
                insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at)
                values (?,?,?,'Room',20,?,0,?,current_timestamp,current_timestamp)
                """, rooms);
        jdbc.batchUpdate("""
                insert into room_state_records(id,room_id,from_status,to_status,changed_at)
                values (?,?,'OCCUPIED','VACANT',?)
                """, states);

        for (int warmup = 0; warmup < 3; warmup++) {
            report(owner).andExpect(status().isOk());
        }
        long[] elapsedMs = new long[5];
        for (int run = 0; run < elapsedMs.length; run++) {
            long start = System.nanoTime();
            var result = report(owner);
            elapsedMs[run] = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            result.andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalRooms").value(2000))
                    .andExpect(jsonPath("$.data.byBuilding.length()").value(50))
                    .andExpect(jsonPath("$.data.availableVacantRooms").value(1950));
        }
        System.out.println("UC69 PostgreSQL HTTP handler times in ms (3 warmups): " + Arrays.toString(elapsedMs));
        assertTrue(Arrays.stream(elapsedMs).max().orElseThrow() <= 1500, Arrays.toString(elapsedMs));
    }
}
