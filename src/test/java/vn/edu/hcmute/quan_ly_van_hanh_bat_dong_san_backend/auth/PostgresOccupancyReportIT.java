package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterAll;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ReportFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.OccupancyTrendReader;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver"})
class PostgresOccupancyReportIT extends OccupancyReportApiTest {

    private static PostgreSQLContainer postgres;

    @Autowired EntityManagerFactory entityManagerFactory;
    @MockitoSpyBean OccupancyTrendReader trendReader;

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
        var leasedRooms = new ArrayList<UUID>();
        var properties = new ArrayList<Object[]>();
        var baseline = Timestamp.from(Instant.parse("2025-10-19T17:00:00Z"));
        for (int buildingIndex = 0; buildingIndex < 50; buildingIndex++) {
            var building = building(owner.id());
            properties.add(new Object[]{UUID.randomUUID(), building.area(), null, baseline});
            properties.add(new Object[]{UUID.randomUUID(), null, building.id(), baseline});
            for (int roomIndex = 0; roomIndex < 40; roomIndex++) {
                UUID id = UUID.randomUUID();
                rooms.add(new Object[]{id, building.floor(), "R%03d".formatted(roomIndex), 2_500_000, roomIndex == 0, baseline});
                String state = roomIndex == 0 ? "MAINTENANCE" : roomIndex == 1 ? "OCCUPIED" : "VACANT";
                states.add(new Object[]{UUID.randomUUID(), id, state, baseline});
                if (roomIndex == 1) {
                    leasedRooms.add(id);
                }
            }
        }
        jdbc.batchUpdate("""
                insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at)
                values (?,?,?,'Room',20,?,0,?,?,current_timestamp)
                """, rooms);
        jdbc.batchUpdate("""
                insert into room_state_records(id,room_id,from_status,to_status,changed_at)
                values (?,?,'OCCUPIED',?,?)
                """, states);

        jdbc.batchUpdate("""
                insert into property_activity_records(id,area_id,building_id,active,changed_at)
                values (?,?,?,true,?)
                """, properties);

        for (var roomId : leasedRooms) {
            var lease = lease(owner.id(), roomId, LocalDate.of(2025, 10, 20), LocalDate.of(2026, 10, 22));
            jdbc.update("update contracts set created_at = ? where id = ?", baseline, lease.contract());
        }

        for (int warmup = 0; warmup < 3; warmup++) {
            report(owner).andExpect(status().isOk());
        }
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            measure(owner, statistics);
        } finally {
            statistics.setStatisticsEnabled(false);
        }
        // Keep the benchmark close to the PDF detail limit while retaining all 2,000 source rooms.
        for (int index = 2; index < 22; index++) {
            var room = (UUID) rooms.get(index)[0];
            jdbc.update("update rooms set maintenance=true where id=?", room);
            state(room, "VACANT", "MAINTENANCE", clock.instant().minusSeconds(1));
        }
        measureExport(owner, "XLSX");
        measureExport(owner, "PDF");
    }

    private void measureExport(Owner owner, String format) throws Exception {
        var body = """
                {"format":"%s","expiryRange":{"fromDate":"2026-11-01","toDate":"2026-11-02"}}
                """.formatted(format);
        export(owner, body).andExpect(status().isOk());
        var thread = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long allocated = thread.getCurrentThreadAllocatedBytes();
        long start = System.nanoTime();
        var response = export(owner, body).andExpect(status().isOk()).andReturn().getResponse();
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        long allocatedBytes = thread.getCurrentThreadAllocatedBytes() - allocated;
        System.out.printf("UC72 PostgreSQL %s, 50 buildings, 2,000 rooms, 50 source leases: %d ms, %,d request-thread allocated bytes, %,d output bytes%n",
                format, elapsed, allocatedBytes, response.getContentAsByteArray().length);
    }

    private void measure(Owner owner, Statistics statistics) throws Exception {
        var historyNanos = new AtomicLong();
        var historyStatements = new AtomicLong();
        doAnswer(invocation -> {
            long before = statistics.getPrepareStatementCount();
            long start = System.nanoTime();
            try {
                return invocation.callRealMethod();
            } finally {
                historyNanos.set(System.nanoTime() - start);
                historyStatements.set(statistics.getPrepareStatementCount() - before);
            }
        }).when(trendReader).read(eq(owner.id()), any(), any(), any(), any(), any());

        long[] elapsedMs = new long[5];
        long[] statements = new long[elapsedMs.length];
        long[] currentMs = new long[elapsedMs.length];
        long[] currentStatements = new long[elapsedMs.length];
        for (int run = 0; run < elapsedMs.length; run++) {
            long before = statistics.getPrepareStatementCount();
            long start = System.nanoTime();
            var result = report(owner);
            long totalNanos = System.nanoTime() - start;
            elapsedMs[run] = TimeUnit.NANOSECONDS.toMillis(totalNanos);
            currentMs[run] = TimeUnit.NANOSECONDS.toMillis(totalNanos - historyNanos.get());
            statements[run] = statistics.getPrepareStatementCount() - before;
            currentStatements[run] = statements[run] - historyStatements.get();
            result.andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalRooms").value(2000))
                    .andExpect(jsonPath("$.data.byBuilding.length()").value(50))
                    .andExpect(jsonPath("$.data.availableVacantRooms").value(1900))
                    .andExpect(jsonPath("$.data.occupancyAnalysis.activeRooms").value(1950))
                    .andExpect(jsonPath("$.data.occupancyAnalysis.occupancyRate").value(2.6))
                    .andExpect(jsonPath("$.data.occupancyAnalysis.trendStatus").value("COMPLETE"));
        }
        System.out.println("UC71 PostgreSQL endpoint (ms, 3 warmups): " + Arrays.toString(elapsedMs)
                + ", prepared statements: " + Arrays.toString(statements));
        System.out.println("UC71 PostgreSQL current and HTTP overhead (ms): " + Arrays.toString(currentMs)
                + ", prepared statements: " + Arrays.toString(currentStatements));
        var day = LocalDate.of(2026, 10, 21);
        var filter = new ReportFilter(null, null, 0, 20, "daysVacant,desc");
        for (int days : new int[]{30, 294, 367}) {
            long before = statistics.getPrepareStatementCount();
            long start = System.nanoTime();
            trendReader.read(owner.id(), filter, day.minusDays(days - 1), day, day, clock.instant());
            System.out.printf("UC71 PostgreSQL history (%d days): %d ms, %d prepared statements%n",
                    days, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start),
                    statistics.getPrepareStatementCount() - before);
        }
        assertTrue(Arrays.stream(currentMs).max().orElseThrow() <= 1500, Arrays.toString(currentMs));
    }
}
