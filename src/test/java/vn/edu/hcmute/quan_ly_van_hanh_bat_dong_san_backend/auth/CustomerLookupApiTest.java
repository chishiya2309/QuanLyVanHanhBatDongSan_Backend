package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Account;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerLookupQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CustomerLookupRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CustomerLookupService;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerLookupMessages.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes.BASE;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.CustomerLookupQuery.Mode.*;

@SpringBootTest(properties = {
                "uc22.api-tests=true",
                "app.notifications.in-app-cron=-",
                "app.notifications.email-dispatch-cron=-",
                "app.notifications.invoice-dispatch-cron=-",
                "app.notifications.invoice-outbox-cron=-",
                "app.notifications.daily-reminder-cron=-",
                "app.auto-draft.cron=-"
})
class CustomerLookupApiTest extends CustomerApiTest {
        static final String SEARCH = BASE + "/search";
        @Autowired
        CustomerLookupService lookup;
        @Autowired
        EntityManagerFactory entityManagerFactory;
        @MockitoSpyBean
        CustomerLookupRepository lookupRepository;

        @Override
        @BeforeEach
        void clean() {
                for (var table : List.of("termination_records", "contract_amendments", "room_tenancies",
                                "rental_contracts", "deposit_contracts", "contracts"))
                        jdbc.update("delete from " + table);
                super.clean();
        }

        @Test
        void independentLookupAndHistoryAllowCustomersWithoutAccountOrRentals() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID customer = create(cookie, "Nguyễn Văn An");
                search(cookie, ALL).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                                .andExpect(jsonPath("$.data.content[0].id").value(customer.toString()))
                                .andExpect(jsonPath("$.data.content[0].rentals").isEmpty())
                                .andExpect(jsonPath("$.data.pageReset").value(false));
                history(cookie, customer).andExpect(status().isOk())
                                .andExpect(jsonPath("$.message").value(EMPTY_HISTORY))
                                .andExpect(jsonPath("$.data.items").isEmpty());
                search(cookie, CURRENT).andExpect(status().isOk()).andExpect(jsonPath("$.message").value(EMPTY_CURRENT))
                                .andExpect(jsonPath("$.data.totalElements").value(0));
                mvc.perform(get(SEARCH).cookie(cookie).param("q", "missing")).andExpect(status().isOk())
                                .andExpect(jsonPath("$.message").value(EMPTY))
                                .andExpect(jsonPath("$.data.totalElements").value(0));
        }

        @Test
        void distinctCustomersArePagedBeforeLoadingAllTheirRooms() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID a = create(cookie, "A"), b = create(cookie, "B");
                UUID roomA = room(a, "A"), roomB = room(a, "B");
                UUID contract = contract(a, "ACTIVE");
                tenancy(contract, roomA, today().minusDays(30), null);
                tenancy(contract, roomB, today().minusDays(20), null);
                tenancy(contract(b, "ACTIVE"), roomA, today().minusDays(10), null);
                mvc.perform(get(SEARCH).cookie(cookie).param("mode", "CURRENT").param("size", "1"))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                                .andExpect(jsonPath("$.data.totalPages").value(2))
                                .andExpect(jsonPath("$.data.content.length()").value(1))
                                .andExpect(jsonPath("$.data.content[0].id").value(a.toString()))
                                .andExpect(jsonPath("$.data.content[0].rentals.length()").value(2));
                mvc.perform(get(SEARCH).cookie(cookie).param("mode", "CURRENT").param("size", "1").param("page", "1"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.content[0].id").value(b.toString()))
                                .andExpect(jsonPath("$.data.last").value(true));
        }

        @Test
        void jpaLookupUsesScalarProjectionsAndConstantQueriesInsteadOfCollectionFetches() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID a = create(cookie, "A"), b = create(cookie, "B");
                UUID room = room(a, "A");
                tenancy(contract(a, "ACTIVE"), room, today().minusDays(10), null);
                tenancy(contract(b, "ACTIVE"), room, today().minusDays(5), null);
                var statistics = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
                boolean enabledBefore = statistics.isStatisticsEnabled();
                statistics.setStatisticsEnabled(true);
                try {
                        statistics.clear();
                        mvc.perform(get(SEARCH).cookie(cookie).param("mode", "CURRENT").param("size", "1"))
                                        .andExpect(status().isOk())
                                        .andExpect(jsonPath("$.data.content.length()").value(1));
                        long firstPageStatements = statistics.getPrepareStatementCount();
                        statistics.clear();
                        mvc.perform(get(SEARCH).cookie(cookie).param("mode", "CURRENT").param("size", "20"))
                                        .andExpect(status().isOk())
                                        .andExpect(jsonPath("$.data.content.length()").value(2));
                        assertEquals(firstPageStatements, statistics.getPrepareStatementCount());
                        assertEquals(0, statistics.getCollectionFetchCount());
                        for (String entity : List.of("Customer", "Room", "RoomTenancy"))
                                assertEquals(0, statistics.getEntityStatistics(
                                                "vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model." + entity)
                                                .getLoadCount());
                } finally {
                        statistics.setStatisticsEnabled(enabledBefore);
                }
        }

        @Test
        void jpaRepositoryPreservesLongOffsetsWithoutIntegerOverflow() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "A"), r = room(c, "A");
                tenancy(contract(c, "ACTIVE"), r, today().minusDays(1), null);
                var query = new CustomerLookupQuery(21_474_837, 100, "A", r, CURRENT);
                var transaction = new TransactionTemplate(transactions);
                transaction.setReadOnly(true);
                assertTrue(transaction.execute(status -> lookupRepository.page(hostId(c), query, today(), query.page()))
                                .isEmpty());
        }

        @Test
        void transferDayOnlyCountsNewRoomAndHistoryPreservesBothIntervals() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "Moving");
                UUID a = room(c, "A"), b = room(c, "B"), contract = contract(c, "ACTIVE");
                UUID oldStay = tenancy(contract, a, today().minusDays(20), today());
                UUID newStay = tenancy(contract, b, today(), today().plusDays(60));
                mvc.perform(get(SEARCH).cookie(cookie).param("roomId", a.toString())).andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.totalElements").value(1))
                                .andExpect(jsonPath("$.data.content[0].rentals.length()").value(2));
                mvc.perform(get(SEARCH).cookie(cookie).param("roomId", a.toString()).param("mode", "CURRENT"))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
                mvc.perform(get(SEARCH).cookie(cookie).param("roomId", b.toString()).param("mode", "CURRENT"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.content[0].rentals.length()").value(1))
                                .andExpect(jsonPath("$.data.content[0].rentals[0].tenancyId")
                                                .value(newStay.toString()));
                history(cookie, c).andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(2))
                                .andExpect(jsonPath("$.data.items[0].roomId").value(b.toString()))
                                .andExpect(jsonPath("$.data.items[0].toDate").value(today().plusDays(60).toString()))
                                .andExpect(jsonPath("$.data.items[0].current").value(true))
                                .andExpect(jsonPath("$.data.items[1].tenancyId").value(oldStay.toString()))
                                .andExpect(jsonPath("$.data.items[1].roomId").value(a.toString()))
                                .andExpect(jsonPath("$.data.items[1].toDate").value(today().toString()))
                                .andExpect(jsonPath("$.data.items[1].current").value(false));
        }

        @Test
        void allActiveContractsAreReturnedAndDeadlineDoesNotCloseAnOpenStay() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "Overdue"), r = room(c, "A");
                UUID first = contract(c, "ACTIVE"), second = contract(c, "ACTIVE");
                jdbc.update("update rental_contracts set end_date=? where id=?", today().minusDays(1), first);
                tenancy(first, r, today().minusDays(20), null);
                tenancy(second, room(c, "B"), today().minusDays(10), null);
                search(cookie, CURRENT).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                                .andExpect(jsonPath("$.data.content[0].rentals.length()").value(2));
        }

        @Test
        void draftsDepositsAndFutureStaysAreNotRentalHistory() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "Planned"), r = room(c, "A");
                tenancy(contract(c, "DRAFT"), r, today().minusDays(10), today().plusDays(20));
                tenancy(contract(c, "ACTIVE"), r, today().plusDays(1), today().plusDays(60));
                search(cookie, ALL).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                                .andExpect(jsonPath("$.data.content[0].rentals").isEmpty());
                UUID deposit = UUID.randomUUID();
                jdbc.update("insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at) values(?,?,?,?, 'DEPOSIT',current_timestamp,current_timestamp)",
                                deposit, hostId(c), c, "D-" + deposit);
                history(cookie, c).andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
                search(cookie, CURRENT).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
        }

        @ParameterizedTest
        @ValueSource(ints = { -1, 0, 30 })
        void contractDeadlineIsAcceptedAndCurrentModeUsesExclusiveEndDate(int endOffset) throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "Scheduled"), contract = contract(c, "ACTIVE");
                LocalDate deadline = today().plusDays(endOffset);
                jdbc.update("update rental_contracts set end_date=? where id=?", deadline, contract);
                tenancy(contract, room(c, "A"), today().minusDays(30), deadline);
                search(cookie, ALL).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                                .andExpect(jsonPath("$.data.content[0].rentals[0].toDate").value(deadline.toString()));
                search(cookie, CURRENT).andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.totalElements").value(endOffset > 0 ? 1 : 0));
                history(cookie, c).andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.items[0].toDate").value(deadline.toString()))
                                .andExpect(jsonPath("$.data.items[0].current").value(endOffset > 0));
        }

        @Test
        void extensionMakesAnExpiredIntervalCurrentOnTheNextLookup() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "Extended"), contract = contract(c, "ACTIVE");
                UUID stay = tenancy(contract, room(c, "A"), today().minusDays(30), today());
                search(cookie, CURRENT).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
                LocalDate extended = today().plusDays(90);
                jdbc.update("update rental_contracts set end_date=? where id=?", extended, contract);
                jdbc.update("update room_tenancies set to_date=? where id=?", extended, stay);
                search(cookie, CURRENT).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                                .andExpect(jsonPath("$.data.content[0].rentals[0].toDate").value(extended.toString()));
                history(cookie, c).andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.items[0].current").value(true));
        }

        @Test
        void invalidIntervalBeyondRequestedPageStillPreventsMisleadingCount() throws Exception {
                Cookie cookie = login(host("owner"));
                create(cookie, "A-valid");
                UUID c = create(cookie, "Z-ambiguous");
                tenancy(contract(c, "ACTIVE"), room(c, "A"), today().minusDays(30), today().minusDays(31));
                history(cookie, c).andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.code").value("RENTAL_DATA_INCONSISTENT"));
                mvc.perform(get(SEARCH).cookie(cookie).param("size", "1")).andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.code").value("RENTAL_DATA_INCONSISTENT"));
        }

        @Test
        void inconsistentContractTypeDoesNotBecomeActualHistory() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "A"), contract = contract(c, "ACTIVE");
                tenancy(contract, room(c, "A"), today().minusDays(1), null);
                jdbc.update("update contracts set contract_type='DEPOSIT' where id=?", contract);
                history(cookie, c).andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.code").value("RENTAL_DATA_INCONSISTENT"));
                search(cookie, CURRENT).andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.code").value("RENTAL_DATA_INCONSISTENT"));
        }

        @Test
        void terminationEvidenceAllowsCheckoutEvenOnContractDeadlineAndReadsAreFresh() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "Ending"), contract = contract(c, "ACTIVE");
                UUID stay = tenancy(contract, room(c, "A"), today().minusDays(10), null);
                search(cookie, CURRENT).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1));
                jdbc.update("update rental_contracts set status='TERMINATED',end_date=? where id=?", today(), contract);
                jdbc.update("update room_tenancies set to_date=? where id=?", today(), stay);
                termination(contract, today());
                search(cookie, CURRENT).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
                history(cookie, c).andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.items[0].current").value(false))
                                .andExpect(jsonPath("$.data.items[0].contractStatus").value("TERMINATED"));
        }

        @Test
        void invalidPageResetsWithContextAndUc21KeepsItsExistingBehavior() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "A"), r = room(c, "A");
                tenancy(contract(c, "ACTIVE"), r, today().minusDays(10), null);
                mvc.perform(get(SEARCH).cookie(cookie).param("mode", "CURRENT").param("q", "A")
                                .param("roomId", r.toString())
                                .param("page", "2147483647").param("size", "100"))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.data.page").value(0))
                                .andExpect(jsonPath("$.data.requestedPage").value(2147483647))
                                .andExpect(jsonPath("$.data.pageReset").value(true))
                                .andExpect(jsonPath("$.data.content[0].id").value(c.toString()));
                mvc.perform(get(SEARCH).cookie(cookie).param("mode", "CURRENT").param("q", "missing").param("page",
                                "2"))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.data.page").value(0))
                                .andExpect(jsonPath("$.data.totalElements").value(0))
                                .andExpect(jsonPath("$.data.pageReset").value(true));
                mvc.perform(get(BASE).cookie(cookie).param("page", "2")).andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.page").value(2))
                                .andExpect(jsonPath("$.data.content").isEmpty());
        }

        @Test
        void keywordOrFieldsAndRoomFilterRetainUc21LiteralSemantics() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "Nguyễn %_!"), r = room(c, "A");
                jdbc.update("update customers set phone='090123',identity_type='PASSPORT',identity_no='AB123' where id=?",
                                c);
                tenancy(contract(c, "ACTIVE"), r, today().minusDays(1), null);
                for (String q : List.of("  nguyễn  ", "0901", "ab123", "%", "_", "!"))
                        mvc.perform(get(SEARCH).cookie(cookie).param("q", q).param("roomId", r.toString()))
                                        .andExpect(status().isOk())
                                        .andExpect(jsonPath("$.data.totalElements").value(1));
                mvc.perform(get(SEARCH).cookie(cookie).param("q", "Nguyen")).andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.totalElements").value(0));
        }

        @ParameterizedTest
        @CsvSource({ "page,-1", "page,no", "page,1.5", "size,0", "size,101", "size,1.5", "roomId,invalid",
                        "mode,OTHER" })
        void lookupValidationIdentifiesTheInvalidField(String field, String value) throws Exception {
                mvc.perform(get(SEARCH).cookie(login(host("owner"))).param(field, value))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.fieldErrors." + field).exists())
                                .andExpect(header().string("Cache-Control", "no-store"));
        }

        @Test
        void longQueryAndMalformedCustomerIdAreValidationErrors() throws Exception {
                Cookie cookie = login(host("owner"));
                mvc.perform(get(SEARCH).cookie(cookie).param("q", "a".repeat(201))).andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.fieldErrors.q").exists());
                mvc.perform(get(BASE + "/invalid/rental-history").cookie(cookie)).andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.fieldErrors.customerId").exists());
        }

        @Test
        void foreignHostCannotLeakRowsCountsRoomsOrHistory() throws Exception {
                Cookie owner = login(host("owner")), other = login(host("other"));
                UUID c = create(owner, "Private"), r = room(c, "A");
                tenancy(contract(c, "ACTIVE"), r, today().minusDays(1), null);
                search(other, ALL).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
                history(other, c).andExpect(status().isNotFound()).andExpect(jsonPath("$.data").doesNotExist());
                history(other, UUID.randomUUID()).andExpect(status().isNotFound());
                mvc.perform(get(SEARCH).cookie(other).param("roomId", r.toString())).andExpect(status().isNotFound());
                mvc.perform(get(SEARCH).cookie(other).param("roomId", UUID.randomUUID().toString()))
                                .andExpect(status().isNotFound());
        }

        @Test
        void foreignRoomLinkIsRejectedAndMissingOwnershipLinkIsNotAnEmptyHistory() throws Exception {
                Cookie owner = login(host("owner")), other = login(host("other"));
                UUID c = create(owner, "A"), foreign = create(other, "Foreign"), r = room(foreign, "A");
                tenancy(contract(c, "ACTIVE"), r, today().minusDays(1), null);
                history(owner, c).andExpect(status().isNotFound());
                search(owner, CURRENT).andExpect(status().isNotFound());
                jdbc.update("update buildings set area_id=null where id=(select building_id from floors where id=(select floor_id from rooms where id=?))",
                                r);
                history(owner, c).andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.code").value("RENTAL_DATA_INCONSISTENT"));
        }

        @ParameterizedTest
        @EnumSource(value = AccountRole.class, names = { "ADMIN", "CUSTOMER" })
        void lookupEndpointsRejectWrongRoles(AccountRole role) throws Exception {
                Account owner = host("owner");
                Cookie ownerCookie = login(owner);
                Account actor = accounts.saveAndFlush(new Account("actor", hash, role));
                if (role == AccountRole.CUSTOMER) {
                        UUID customerId = create(ownerCookie, "Actor");
                        jdbc.update("update customers set account_id=? where id=?", actor.getId(), customerId);
                }
                Cookie cookie = login(actor);
                search(cookie, ALL).andExpect(status().isForbidden())
                                .andExpect(header().string("Cache-Control", "no-store"));
                history(cookie, UUID.randomUUID()).andExpect(status().isForbidden());
        }

        @Test
        void expiredOrRevokedSessionsFailApiAndDirectServiceCalls() throws Exception {
                var owner = host("owner");
                Cookie cookie = login(owner);
                UUID c = create(cookie, "A");
                identify(owner);
                jdbc.update("update auth_sessions set revoked_at=? where account_id=?",
                                java.sql.Timestamp.from(clock.instant()), owner.getId());
                assertEquals(401,
                                assertThrows(CustomerFailure.class, () -> lookup.search(query())).getStatus().value());
                assertEquals(401, assertThrows(CustomerFailure.class, () -> lookup.history(c)).getStatus().value());
                search(cookie, ALL).andExpect(status().isUnauthorized())
                                .andExpect(header().string("Cache-Control", "no-store"));
                cookie = login(owner);
                clock.advance(Duration.ofMinutes(16));
                history(cookie, c).andExpect(status().isUnauthorized());
                mvc.perform(get(SEARCH)).andExpect(status().isUnauthorized());
        }

        @Test
        void databaseFailuresAreOperationSpecificAndNeverMasqueradeAsEmptySuccess() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "A");
                doThrow(new IllegalStateException("private SQL")).when(lookupRepository).count(any(), any(), any());
                search(cookie, ALL).andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.message").value(SEARCH_FAILURE))
                                .andExpect(jsonPath("$.data").doesNotExist());
                doThrow(new IllegalStateException("private SQL")).when(lookupRepository).history(any(), any(), any());
                history(cookie, c).andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.message").value(HISTORY_FAILURE));
        }

        @Test
        void pageFailureDoesNotReturnSuccessfulCountWithMissingContent() throws Exception {
                Cookie cookie = login(host("owner"));
                create(cookie, "A");
                doThrow(new IllegalStateException("private SQL")).when(lookupRepository).page(any(), any(), any(),
                                anyInt());
                search(cookie, ALL).andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.message").value(SEARCH_FAILURE))
                                .andExpect(jsonPath("$.data").doesNotExist());
        }

        @Test
        void historyDoesNotSilentlyLimitTheNumberOfIntervals() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "Long history"), r = room(c, "A"), contract = contract(c, "ACTIVE");
                for (int i = 0; i < 105; i++) {
                        LocalDate from = today().minusDays(150).plusDays(i);
                        tenancy(contract, r, from, i == 104 ? null : from.plusDays(1));
                }
                history(cookie, c).andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(105));
        }

        @Test
        void clearingFiltersAndReturningFromHistoryKeepCurrentModeAndReloadTheRequestedPage() throws Exception {
                Cookie cookie = login(host("owner"));
                UUID c = create(cookie, "Current"), r = room(c, "A");
                create(cookie, "Former");
                tenancy(contract(c, "ACTIVE"), r, today().minusDays(2), null);
                mvc.perform(get(SEARCH).cookie(cookie).param("mode", "CURRENT").param("q", "Current").param("size",
                                "1"))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1));
                history(cookie, c).andExpect(status().isOk());
                mvc.perform(get(SEARCH).cookie(cookie).param("mode", "CURRENT").param("q", "  ").param("page", "0")
                                .param("size", "1"))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                                .andExpect(jsonPath("$.data.content[0].id").value(c.toString()));
        }

        @Test
        void businessDateUsesVietnamZoneAndLookupDoesNotMutateBusinessRows() throws Exception {
                Account owner = host("owner");
                Cookie cookie = login(owner);
                UUID c = create(cookie, "A"), r = room(c, "A"), contract = contract(c, "ACTIVE");
                UUID stay = tenancy(contract, r, today().plusDays(1), null);
                var before = jdbc.queryForMap("select * from room_tenancies where id=?", stay);
                clock.advance(Duration.ofHours(17));
                cookie = login(owner);
                search(cookie, CURRENT).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1));
                history(cookie, c).andExpect(status().isOk());
                assertEquals(before, jdbc.queryForMap("select * from room_tenancies where id=?", stay));
                assertEquals("ACTIVE", jdbc.queryForObject("select status from rental_contracts where id=?",
                                String.class, contract));
                assertEquals(0L, jdbc.queryForObject("select version from customers where id=?", Long.class, c));
        }

        @Test
        void lookupOpenApiIncludesErrorsPaginationAndCookieOnlySecurity() throws Exception {
                var doc = json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn()
                                .getResponse().getContentAsString());
                for (String path : List.of(SEARCH, BASE + "/{customerId}/rental-history")) {
                        var operation = doc.path("paths").path(path).path("get");
                        for (String code : List.of("400", "401", "403", "404", "500"))
                                assertTrue(operation.path("responses").path(code).toString().contains("ErrorResponse"));
                        assertTrue(operation.path("security").toString().contains("accessCookie"));
                        assertFalse(operation.path("security").toString().contains("csrfHeader"));
                }
                assertTrue(doc.path("components").path("schemas").path("LookupPage").toString()
                                .contains("requestedPage"));
        }

        ResultActions search(Cookie cookie, CustomerLookupQuery.Mode mode) throws Exception {
                return mvc.perform(get(SEARCH).cookie(cookie).param("mode", mode.name()));
        }

        ResultActions history(Cookie cookie, UUID customerId) throws Exception {
                return mvc.perform(get(BASE + "/" + customerId + "/rental-history").cookie(cookie));
        }

        LocalDate today() {
                return clock.instant().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
        }

        CustomerLookupQuery query() {
                return new CustomerLookupQuery(0, 20, null, null, ALL);
        }

        UUID hostId(UUID customerId) {
                return jdbc.queryForObject("select host_id from customers where id=?", UUID.class, customerId);
        }

        UUID room(UUID customerId, String code) {
                UUID area = UUID.randomUUID(), building = UUID.randomUUID(), floor = UUID.randomUUID(),
                                room = UUID.randomUUID();
                jdbc.update("insert into areas(id,host_id,name,active,created_at,updated_at) values(?,?,'Area',true,current_timestamp,current_timestamp)",
                                area, hostId(customerId));
                jdbc.update("insert into buildings(id,area_id,name,active,created_at,updated_at) values(?,?,'Building',true,current_timestamp,current_timestamp)",
                                building, area);
                jdbc.update("insert into floors(id,building_id,name,level,created_at,updated_at) values(?,?,'Floor',1,current_timestamp,current_timestamp)",
                                floor, building);
                jdbc.update("insert into rooms(id,floor_id,code,name,area,default_rent,default_deposit,maintenance,created_at,updated_at) values(?,?,?,'Room',20,1000000,0,false,current_timestamp,current_timestamp)",
                                room, floor, code);
                return room;
        }

        UUID contract(UUID customerId, String status) {
                UUID contract = UUID.randomUUID();
                jdbc.update("insert into contracts(id,host_id,customer_id,contract_number,contract_type,created_at,updated_at) values(?,?,?,?,'RENTAL',current_timestamp,current_timestamp)",
                                contract, hostId(customerId), customerId, "R-" + contract);
                jdbc.update("insert into rental_contracts(id,start_date,end_date,deposit_required,cycle_months,billing_anchor,status) values(?,?,?,0,1,1,?)",
                                contract, today().minusDays(60), today().plusDays(60), status);
                return contract;
        }

        UUID tenancy(UUID contract, UUID room, LocalDate from, LocalDate to) {
                UUID stay = UUID.randomUUID();
                jdbc.update("insert into room_tenancies(id,rental_contract_id,room_id,from_date,to_date,rent,created_at,updated_at) values(?,?,?,?,?,1000000,current_timestamp,current_timestamp)",
                                stay, contract, room, from, to);
                return stay;
        }

        void termination(UUID contract, LocalDate date) {
                jdbc.update("insert into termination_records(id,rental_contract_id,ended_at,deposit_held,debt_remaining,deduction_amount,refund_due,reason,status,recorded_at) values(?,?,?,0,0,0,0,'Ended','CONFIRMED',current_timestamp)",
                                UUID.randomUUID(), contract, date);
        }
}
