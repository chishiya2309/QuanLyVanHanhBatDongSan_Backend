package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.sql.Timestamp;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.test.context.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.flyway.enabled=true","spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver"})
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
class PostgresFloorDeletionIT {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired HostRepository hosts;
    @Autowired PasswordEncoder encoder;
    @Autowired MutableClock clock;
    @Autowired HostAccountCreator creator;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean ProfileImageStorageService images;
    String hash;

    static final String PASSWORD = "catalog-password-123";

    Account host(String prefix) {
        int number = ThreadLocalRandom.current().nextInt(10000000, 99999999);
        String name = prefix + number;
        return new TransactionTemplate(transactions).execute(s -> creator.create(name + "@example.test", name,
                "+849" + number, hash));
    }
    Cookie login(Account actor) throws Exception {
        return AuthApiTest.cookie(write(post("/api/v1/auth/login"), null,
                json.writeValueAsString(Map.of("loginName", actor.getLoginName(), "password", PASSWORD)))
                .andExpect(status().isOk()).andReturn(), "crm_access");
    }
    ResultActions write(MockHttpServletRequestBuilder route, Cookie cookie, String body) throws Exception {
        var request = CsrfTestClient.protect(mvc, route).contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(cookie == null ? request : request.cookie(cookie));
    }

    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) { PostgresAuthIT.database(registry); }
    @AfterAll static void stopContainer() { PostgresAuthIT.stopContainer(); }

    private final UUID building = UUID.randomUUID(), floor = UUID.randomUUID();
    private final String base = "/api/v1/buildings/" + building;
    private final String path = base + "/floors/" + floor;
    private final String room = """
        {"floorId":"%s","expectedFloorLevel":4,"code":"P401","name":"Phòng 401","area":22,"defaultRent":4000000,"defaultDeposit":4000000}
        """.formatted(floor);
    private Cookie cookie;

    @BeforeEach void seedFloor() throws Exception {
        hash = encoder.encode(PASSWORD);
        var actor = host("floorOwner");
        cookie = login(actor);
        UUID hostId = hosts.findByAccountId(actor.getId()).orElseThrow().getId();
        UUID area = UUID.randomUUID();
        var at = Timestamp.from(clock.instant());
        jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)",area,hostId,"Area",at,at);
        jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values(?,?,?,true,?,?)",building,area,"A",at,at);
        jdbc.update("insert into floors(id,building_id,name,level,created_at,updated_at) values(?,?,?,4,?,?)",floor,building,"Tầng 4",at,at);
    }

    @Test void deleteLastFloorAndReuseLevelWithoutReusingStaleId() throws Exception {
        write(delete(path), cookie, "").andExpect(status().isNoContent());
        write(delete(path), cookie, "").andExpect(status().isNotFound());
        write(post(base + "/floors"), cookie, "{\"level\":4,\"name\":\"Tầng 4\"}").andExpect(status().isCreated());
        write(post(base + "/rooms"), cookie, room).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.fieldErrors.floorId").value("Tầng được chọn không hợp lệ"));
        assertEquals(0, jdbc.queryForObject("select count(*) from rooms where floor_id=?", Integer.class, floor));
    }

    @Test void protectOwnerAndInactiveBuilding() throws Exception {
        write(delete(path), null, "").andExpect(status().isUnauthorized());
        write(delete(path), login(host("otherOwner")), "").andExpect(status().isNotFound());
        jdbc.update("update buildings set active=false where id=?", building);
        write(delete(path), cookie, "").andExpect(status().isNotFound());
        assertEquals(1, jdbc.queryForObject("select count(*) from floors where id=?", Integer.class, floor));
    }

    @Test void neverCascadeEvenWhenVacantOrUnderMaintenance() throws Exception {
        var at = Timestamp.from(clock.instant());
        jdbc.update("insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at) values(?,?,'401','Room',22,100,0,false,?,?)",UUID.randomUUID(),floor,at,at);
        write(delete(path), cookie, "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Không thể xóa tầng vì tầng này có 1 phòng."));
        jdbc.update("update rooms set maintenance=true where floor_id=?", floor);
        write(delete(path), cookie, "").andExpect(status().isConflict());
        assertEquals(1, jdbc.queryForObject("select count(*) from rooms where floor_id=?", Integer.class, floor));
    }

    @Test void preserveReservationsLeasesInvoicesAndServiceConfigs() throws Exception {
        var at = Timestamp.from(clock.instant());
        UUID owner = jdbc.queryForObject("select a.host_id from areas a join buildings b on b.area_id=a.id where b.id=?", UUID.class, building);
        UUID customer = UUID.randomUUID(), rental = UUID.randomUUID(), deposit = UUID.randomUUID();
        UUID occupied = UUID.randomUUID(), reserved = UUID.randomUUID(), tenancy = UUID.randomUUID(), period = UUID.randomUUID();
        jdbc.update("insert into customers(id,host_id,full_name) values(?,?,'Tenant')", customer, owner);
        for (UUID id : new UUID[]{occupied, reserved}) {
            jdbc.update("insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at) values(?,?,?,'Room',22,100,0,false,?,?)",
                    id, floor, id.equals(occupied) ? "P401" : "P402", at, at);
        }
        jdbc.update("insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at) values(?,?,?,?,'DEPOSIT',?,?)",
                deposit, owner, customer, "D-" + deposit, at, at);
        jdbc.update("insert into deposit_contracts(id,room_id,amount_required,reserved_from,move_in_date,status) values(?,?,100,'2026-01-01','2027-01-01','RESERVED')",
                deposit, reserved);
        jdbc.update("insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at) values(?,?,?,?,'RENTAL',?,?)",
                rental, owner, customer, "R-" + rental, at, at);
        jdbc.update("insert into rental_contracts(id,start_date,end_date,deposit_required,cycle_months,billing_anchor,status) values(?,'2026-01-01','2027-01-01',0,1,1,'ACTIVE')", rental);
        jdbc.update("insert into room_tenancies(id,rental_contract_id,room_id,from_date,rent,created_at,updated_at) values(?,?,?,'2026-01-01',100,?,?)", tenancy,rental,occupied,at,at);
        jdbc.update("insert into billing_periods(id,tenancy_id,from_date,to_date,cycle_start,cycle_end,status) values(?,?,'2026-10-01','2026-11-01','2026-10-01','2026-11-01','OPEN')",period,tenancy);
        jdbc.update("insert into invoices(id,period_id,lifecycle,due_date) values(?,?,'DRAFT','2026-11-05')",UUID.randomUUID(),period);
        jdbc.update("""
                insert into room_service_configs(id,room_id,service_id,applied_at,default_quantity,initialized_at,created_at,updated_at,application_source)
                select ?,?,id,?,0,?,?,?,'ROOM_PRIVATE' from catalog_services where host_id=? limit 1
                """,UUID.randomUUID(),occupied,at,at,at,at,owner);

        write(delete(path), cookie, "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Không thể xóa tầng vì tầng này có 2 phòng."));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from room_tenancies t join billing_periods p on p.tenancy_id=t.id
                join invoices i on i.period_id=p.id join room_service_configs c on c.room_id=t.room_id
                where t.id=? and i.period_id=?
                """, Integer.class, tenancy, period));
        assertEquals(1, jdbc.queryForObject("select count(*) from deposit_contracts where room_id=?", Integer.class, reserved));
    }

    @Test void rejectFloorFromAnotherBuilding() throws Exception {
        UUID other = UUID.randomUUID();
        jdbc.update("""
                insert into buildings(id,area_id,name,active,created_at,updated_at)
                select ?,area_id,'B',true,created_at,updated_at from buildings where id=?
                """,other,building);
        String otherPath = "/api/v1/buildings/" + other;
        write(delete(otherPath + "/floors/" + floor), cookie, "").andExpect(status().isNotFound());
        write(post(otherPath + "/rooms"), cookie, room).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.fieldErrors.floorId").value("Tầng được chọn không hợp lệ"));
        write(delete(path), cookie, "").andExpect(status().isNoContent());
    }
    @Test void validateLevelBeforeCheckingDuplicatesOnCreateAndUpdate() throws Exception {
        String collection = base + "/floors";
        String update = "{\"version\":0,\"name\":\"Tầng mới\",\"level\":%s}";
        String payload = "{\"name\":\"Tầng mới\",\"level\":%s}";
        for (String value : new String[]{"2.5", "4.5", "-1.5", "2.0", "1e3", "\"hai\"", "\"2\"", "true",
                "2147483648", "-2147483649", "null"}) {
            String message = switch (value) {
                case "2147483648", "-2147483649" -> "Cấp tầng ngoài phạm vi cho phép.";
                case "null" -> "Vui lòng nhập cấp tầng.";
                default -> "Cấp tầng phải là số nguyên.";
            };
            for (boolean editing : new boolean[]{false, true}) {
                write(editing ? put(path) : post(collection), cookie, (editing ? update : payload).formatted(value)).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.fieldErrors.level").value(message));
            }
        }
        write(post(collection), cookie, "{\"name\":\"Tầng mới\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.level").value("Vui lòng nhập cấp tầng."));
        write(post(collection), cookie, "{\"name\":\"   \",\"level\":2}").andExpect(status().isBadRequest());
        assertEquals(1, jdbc.queryForObject("select count(*) from floors where building_id=?", Integer.class, building));
        assertEquals(4, jdbc.queryForObject("select level from floors where id=?", Integer.class, floor));
        write(post(collection), cookie, payload.formatted("2")).andExpect(status().isCreated());
        write(post(collection), cookie, payload.formatted("2.5")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.level").value("Cấp tầng phải là số nguyên."));
        for (boolean editing : new boolean[]{false, true}) {
            write(editing ? put(path) : post(collection), cookie, (editing ? update : payload).formatted("2")).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.fieldErrors.level").value("Cấp tầng đã tồn tại trong tòa nhà này"));
        }
        int version = 0;
        for (int level : new int[]{4, 0, -1, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            write(put(path), cookie, update.replace(":0,", ":" + version++ + ",").formatted(level)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.level").value(level));
        }
    }

    @Test void enforcePriceLimitWithoutChangingExistingLargePrices() throws Exception {
        String endpoint = base + "/rooms";
        for (String field : new String[]{"defaultRent", "defaultDeposit"}) {
            String invalid = room.replace("\"" + field + "\":4000000", "\"" + field + "\":999999999999999999");
            write(post(endpoint), cookie, invalid).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors." + field).isNotEmpty());
        }
        String large = room.replace("\"defaultRent\":4000000", "\"defaultRent\":150000000")
                .replace("\"defaultDeposit\":4000000", "\"defaultDeposit\":450000000");
        write(post(endpoint), cookie, large).andExpect(status().isCreated());
        UUID id = jdbc.queryForObject("select id from rooms where floor_id=? and default_rent=150000000 and default_deposit=450000000", UUID.class, floor);
        String path = endpoint + "/" + id;
        String prices = "{\"defaultRent\":%s,\"defaultDeposit\":%s}";
        write(put(path), cookie, prices.formatted("999999999999","999999999999")).andExpect(status().isOk());
        write(put(path), cookie, prices.formatted("1","1000000000000")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.defaultDeposit").isNotEmpty());
        jdbc.update("update rooms set default_rent=999999999999999 where id=?", id);
        write(put(path), cookie, prices.formatted("999999999999999","0")).andExpect(status().isOk());
        write(put(path), cookie, prices.formatted("1000000000000","0")).andExpect(status().isBadRequest());
        assertEquals(999999999999999L, jdbc.queryForObject("select default_rent from rooms where id=?", Long.class, id));
    }

    @Test void reportLengthLimitsAndPersistExactBoundaryValues() throws Exception {
        String name = "Đ".repeat(100);
        String change = "{\"name\":\"%s\",\"level\":4,\"version\":0}";
        write(put(path), cookie, change.formatted(name + "X")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Tên tầng không được vượt quá 100 ký tự"))
                .andExpect(jsonPath("$.fieldErrors.name").value("Tên tầng không được vượt quá 100 ký tự"));
        write(put(path), cookie, change.formatted(name)).andExpect(status().isOk());
        assertEquals(name, jdbc.queryForObject("select name from floors where id=?", String.class, floor));
        String code = "A".repeat(50);
        String title = "ệ".repeat(150);
        write(post(base + "/rooms"), cookie, room.replace("P401", code + "X").replace("Phòng 401", title + "X"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.code").value("Mã phòng không được vượt quá 50 ký tự"))
                .andExpect(jsonPath("$.fieldErrors.name").value("Tên phòng không được vượt quá 150 ký tự"));
        write(post(base + "/rooms"), cookie, room.replace("P401", code).replace("Phòng 401", title))
                .andExpect(status().isCreated());
        assertEquals(title, jdbc.queryForObject("select name from rooms where floor_id=? and code=?", String.class, floor, code));
    }

    @Test void roomAreaPreservesBothDecimalPlacesAndReportsMaximum() throws Exception {
        write(post(base + "/rooms"), cookie, room.replace("\"area\":22", "\"area\":999999999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.area").value("undefined"));
        int index = 0;
        for (String value : new String[]{"18.5", "24.75", "99999999.99"}) {
            String code = "P10" + ++index;
            String payload = room.replace("P401", code).replace("\"area\":22", "\"area\":" + value);
            write(post(base + "/rooms"), cookie, payload).andExpect(status().isCreated());
            var stored = jdbc.queryForObject("select area from rooms where floor_id=? and code=?",
                    java.math.BigDecimal.class, floor, code);
            assertEquals(0, new java.math.BigDecimal(value).compareTo(stored));
        }
    }

    @Test void invalidRoomAreaNeverCreatesAPartialRoom() throws Exception {
        for (String value : new String[]{"0", "-15", "\"hai mươi\"", "\"@#$%\"", "0.001", "100000000"}) {
            String invalid = room.replace("\"area\":22", "\"area\":" + value);
            write(post(base + "/rooms"), cookie, invalid).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.area").isNotEmpty());
        }
        assertEquals(0, jdbc.queryForObject("select count(*) from rooms where floor_id=?", Integer.class, floor));
        write(post(base + "/rooms"), cookie, room.replace("\"area\":22", "\"area\":0.01"))
                .andExpect(status().isCreated());
    }

    @Test void concurrentFloorCreationOnlyAcceptsOneRequest() throws Exception {
        var barrier = new CyclicBarrier(2);
        Callable<Integer> create = () -> {
            barrier.await(10, TimeUnit.SECONDS);
            return write(post(base + "/floors"), cookie, "{\"name\":\"Tầng 1\",\"level\":1}")
                    .andReturn().getResponse().getStatus();
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(create);
            var second = pool.submit(create);
            var results = java.util.stream.Stream.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS))
                    .sorted().toList();
            assertEquals(java.util.List.of(201, 409), results);
        }
        assertEquals(1, jdbc.queryForObject("select count(*) from floors where building_id=? and level=1", Integer.class, building));
    }

    @Test void staleEditorCannotOverwriteRenameAndRoomUsesLatestName() throws Exception {
        String change = "{\"version\":0,\"name\":\"Tầng mới\",\"level\":4}";
        write(put(path), cookie, change).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        write(put(path), cookie, change.replace("mới", "cũ")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FLOOR_VERSION_CONFLICT"));
        write(post(base + "/rooms"), cookie, room).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.floorName").value("Tầng mới"));
        write(post(base + "/rooms"), cookie, room).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_CODE_DUPLICATE"));
    }

    @Test void rejectUnconfirmedPlacementAndPreserveIndependentFloor() throws Exception {
        write(post(base + "/floors"), cookie, "{\"name\":\"Tầng 8\",\"level\":8}").andExpect(status().isCreated());
        write(put(path), cookie, "{\"version\":0,\"name\":\"Tầng 3\",\"level\":3}").andExpect(status().isOk());
        write(post(base + "/rooms"), cookie, room).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FLOOR_LEVEL_CHANGED"));
        assertEquals(0, jdbc.queryForObject("select count(*) from rooms where floor_id=?", Integer.class, floor));
        assertEquals(2, jdbc.queryForObject("select count(*) from floors where building_id=?", Integer.class, building));
        write(post(base + "/rooms"), cookie, room.replace("Level\":4", "Level\":3")).andExpect(status().isCreated());
    }

    @Test void concurrentRoomAndFloorWritesHaveOneWinner() throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var create = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return write(post(base + "/rooms"), cookie, room).andReturn().getResponse().getStatus();
            });
            var remove = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return write(delete(path), cookie, "").andReturn().getResponse().getStatus();
            });
            int created = create.get(30, TimeUnit.SECONDS), deleted = remove.get(30, TimeUnit.SECONDS);
            assertTrue(created == 201 && deleted == 409 || created == 404 && deleted == 204,
                    "create=" + created + " delete=" + deleted);
            assertEquals(created == 201 ? 1 : 0, jdbc.queryForObject("select count(*) from rooms where floor_id=?", Integer.class, floor));
        }
    }
}
