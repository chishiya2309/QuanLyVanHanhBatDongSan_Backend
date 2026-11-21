# UC22 — Customer lookup and rental history

- [x] Add scoped, read-only lookup queries and validate rental relationships and intervals before counting.
- [x] Add separate REST endpoints, DTOs, validation and operation-specific errors/OpenAPI.
- [x] Exercise main flow and alternatives a–o, direct service authorization and UC21 compatibility.
- [x] Run PostgreSQL query tests, regression checks and package; document evidence and limitations.

Decisions: separate endpoints; shared q plus room/mode; no changes to source rental workflows or legacy data; invalid relationships and intervals fail explicitly; half-open stay dates in Asia/Ho_Chi_Minh.

Initial verification: 1,011 default regression tests passed; UC22/UC21 package run passed 179 tests (84 H2 API, 85 PostgreSQL API/snapshot, 10 direct-service authorization); 4 Swagger/CSRF JavaScript tests passed. See docs/UC22.md.

## JPA refactor

- [x] Replace JDBC/ResultSet with EntityManager, JPQL scalar projections and batched relationship queries.
- [x] Keep native JPA checks for corrupt inheritance and long offsets; preserve the API contract.
- [x] Verify H2/PostgreSQL behavior, constant query count, no entity/collection hydration and packaging; update documentation.

JPA verification: 198 tests passed (86 H2 API, 87 PostgreSQL API/snapshot, 15 Customer account API, 10 direct-service authorization); package succeeded. Fixed generic error-handler fallthrough while preserving its switch structure.
