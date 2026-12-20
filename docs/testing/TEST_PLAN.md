# KẾ HOẠCH KIỂM THỬ PHẦN MỀM (TEST PLAN)

**Dự án:** Hệ thống Quản lý Vận hành Bất động sản (**RentOps**) — Phiên bản 1.0  
**Học phần:** Tiểu luận chuyên ngành (TLCN) — Trường ĐH Sư phạm Kỹ thuật TP.HCM (HCMUTE)

| Hạng mục | Thông tin | Ngày / Trạng thái |
|---|---|---|
| **Tác giả (Test Lead / QA)** | Nhóm thực hiện (`23110110`, `23110078`) | 08/12/2026 |
| **Thông qua (Giảng viên hướng dẫn / PM)** | GVHD học phần TLCN | Chờ duyệt |
| **Phiên bản tài liệu** | `1.0` | Bản chính thức (Baseline) |
| **Chuẩn đối chiếu** | Rubric Đánh giá Đồ án CNPM v2 — **Tiêu chí TC2.5** | Mức mục tiêu: **Tối đa (100%)** |

---

## Lịch sử phiên bản

| Ngày (dd/mm/yyyy) | Phiên bản | Vị trí | Nội dung sửa đổi | Ghi chú |
|---|---|---|---|---|
| 08/12/2026 | 1.0 | Toàn bộ tài liệu | Khởi tạo Kế hoạch kiểm thử tổng thể 5 tầng theo mẫu chuẩn & số liệu baseline T1 | Áp dụng cho cả Backend & Frontend |

---

## Thuật ngữ và viết tắt

| STT | Thuật ngữ / Viết tắt | Ý nghĩa |
|---|---|---|
| 1 | **AC (Acceptance Criteria)** | Tiêu chí chấp nhận của từng Use Case / User Story |
| 2 | **BVA (Boundary Value Analysis)** | Kỹ thuật phân tích giá trị biên trong kiểm thử hộp đen |
| 3 | **CI/CD** | Tích hợp liên tục / Triển khai liên tục (Jenkins Pipeline) |
| 4 | **E2E (End-to-End)** | Kiểm thử đầu-cuối mô phỏng hành vi người dùng thật trên trình duyệt |
| 5 | **EP (Equivalence Partitioning)** | Kỹ thuật phân hoạch tương đương trong kiểm thử hộp đen |
| 6 | **RBAC** | Kiểm soát truy cập dựa trên vai trò (`ADMIN`, `HOST`, `CUSTOMER`) |
| 7 | **RTM (Requirement Traceability Matrix)** | Ma trận truy vết yêu cầu từ UC/AC tới Test Case và mã nguồn kiểm thử |
| 8 | **SAST** | Phân tích bảo mật mã nguồn tĩnh (SonarQube) |
| 9 | **SLO** | Mục tiêu mức dịch vụ hiệu năng (ví dụ: `p95 < 500ms`, `error rate < 1%`) |
| 10 | **UC** | Use Case (Ca sử dụng trong đặc tả hệ thống RentOps, UC01–UC92) |

---

## Tài liệu tham khảo

| STT | Tên tài liệu | Nguồn | Ghi chú |
|---|---|---|---|
| 1 | `Danh sách usecase.docx` & `Danh sách yêu cầu.docx` | Nhóm dự án | Cơ sở xác định phạm vi chức năng & AC |
| 2 | `Rubric_Do_An_Mon_Hoc_CNPM_v2.docx` (mục **TC2.5**) | Bộ môn CNPM | Ngưỡng định lượng nghiệm thu kiểm thử |
| 3 | `software-testing-plan.md` | Nhóm dự án | Kế hoạch triển khai chi tiết T1–T9 và Phase X |
| 4 | `docs/testing/BLACKBOX_TEST_DESIGN.md` & `RTM.md` | QA / Dev | Thiết kế test case hộp đen & ma trận truy vết |
| 5 | `docs/testing/BUG_LIFECYCLE.md` | QA / Dev | Quy trình quản lý vòng đời lỗi & regression test |

---

## MỤC LỤC

1. [Tổng quan](#1-tổng-quan)
2. [Chiến lược kiểm thử](#2-chiến-lược-kiểm-thử)
3. [Tài nguyên](#3-tài-nguyên)
4. [Các mốc kiểm thử (Test Milestones)](#4-các-mốc-kiểm-thử-test-milestones)
5. [Các tài liệu, báo cáo kiểm thử cần có](#5-các-tài-liệu-báo-cáo-kiểm-thử-cần-có)
6. [Đánh giá rủi ro và kế hoạch giảm thiểu](#6-đánh-giá-rủi-ro-và-kế-hoạch-giảm-thiểu)

---

## 1. TỔNG QUAN

### 1.1 Mục đích
Tài liệu này mô tả kế hoạch kiểm thử tổng thể cho hệ thống **Quản lý Vận hành Bất động sản (RentOps — Phiên bản 1.0)** nhằm:
- Xác định rõ mục tiêu, phạm vi, chiến lược **5 tầng kiểm thử**, tiêu chí vào/ra (Entry/Exit), môi trường, công cụ và tiến độ kiểm thử.
- Đảm bảo phần mềm đáp ứng đầy đủ các tiêu chí nghiệp vụ (Acceptance Criteria) và đạt mức điểm tối đa của **Rubric TC2.5 – Kiểm thử phần mềm**:
  - Triển khai **≥ 4 tầng kiểm thử** (mục tiêu thực tế: **5 tầng**).
  - Độ phủ dòng lệnh (Line Coverage) trên các mô-đun cốt lõi **≥ 70%** kèm báo cáo coverage.
  - Tỉ lệ test case tự động hóa **≥ 70%**.
  - **100% test pass** ở lần chạy CI cuối cùng.
  - **0 defect mức Critical/Blocker** còn tồn tại vào thời điểm bảo vệ, có bug tracker quản lý vòng đời lỗi & regression test.
  - Test case truy vết được tới Acceptance Criteria, bao phủ đầy đủ **ca chuẩn (happy)**, **ca âm (negative)** và **ca biên (boundary)**.

### 1.2 Phạm vi

#### Trong phạm vi kiểm thử (In-Scope)
- **Kiểm thử 5 tầng xuyên suốt cả Backend và Frontend:**
  1. **Unit Test** (Kiểm thử đơn vị)
  2. **Integration Test** (Kiểm thử tích hợp CSDL, Flyway, Spring Context, Component/Hook)
  3. **API / Contract Test** (Kiểm thử hợp đồng REST API, HTTP status, CSRF, RBAC, Validation)
  4. **E2E / UI Test** (Kiểm thử giao diện và luồng nghiệp vụ đầu-cuối trên trình duyệt)
  5. **Non-Functional Test** (Kiểm thử phi chức năng: Bảo mật DevSecOps + Hiệu năng/Chịu tải API)
- **Các nhóm phân hệ nghiệp vụ cốt lõi (UC01–UC92):**
  1. Xác thực, phiên làm việc, phân quyền & tài khoản (Đăng ký Host, Đăng nhập, Google OAuth2/OIDC, Hồ sơ, Đổi/Khôi phục mật khẩu, Quản lý tài khoản Host/Customer — UC01–UC07).
  2. Tổng quan & Dashboard vận hành (UC09).
  3. Quản lý Khu vực, Tòa nhà, Phòng & Chính sách thanh toán phòng (UC10–UC16, UC42).
  4. Quản lý Tài sản, Bố trí tài sản & Lịch sử vị trí/tình trạng (UC17–UC18).
  5. Danh mục Dịch vụ, Chính sách dịch vụ, Cấu hình dịch vụ phòng & Tạm tính (UC19–UC20, UC36, UC39).
  6. Quản lý Khách thuê, Hồ sơ lưu trú & Tra cứu (UC21–UC22).
  7. Hợp đồng đặt cọc, Hợp đồng thuê, Bàn giao & Kết thúc hợp đồng (UC24–UC35).
  8. Ghi chỉ số điện/nước theo kỳ, Tính sản lượng & Chi phí tạm tính (UC37–UC40).
  9. Lập nháp, Phát hành, Gửi, Xuất/In Hóa đơn & Thanh toán VietQR / Duyệt chứng từ (UC45–UC53).
  10. Sổ quỹ thu chi, Thu chi thủ công, Sổ tiền cọc & Báo cáo tài chính / Tỷ lệ lấp đầy (UC54–UC60).
- **Mô-đun cốt lõi áp dụng ngưỡng Line Coverage ≥ 70%:**
  - **Backend:** `service`, `service/impl`, `meter`, `provisional/*`, `usage`, `notification`, `security`, `validation` (loại trừ `model`, `config`, `dto`, `*Application`).
  - **Frontend:** `src/services/**`, `src/hooks/**`, `src/schemas/**`, `src/utils/**`, và các component luồng chính trong `src/components/**` (loại trừ `src/types/**`, `src/mocks/**`, `src/assets/**`, `src/main.tsx`).

#### Ngoài phạm vi kiểm thử (Out-of-Scope)
- Kiểm thử hạ tầng thật của các dịch vụ bên thứ ba (Google OAuth production, Brevo SMTP thật, BankHub ngân hàng thật, AWS S3/ECS SLA) — các tích hợp này được kiểm thử thông qua mock/fake provider, stub hoặc sandbox.
- Kiểm thử tương thích trên các trình duyệt cũ không còn hỗ trợ (IE11) hoặc thiết bị di động native (ứng dụng là Web SPA Responsive).
- Kiểm thử xâm nhập thực tế (Penetration Testing thủ công trên hạ tầng production AWS).

### 1.3 Giới thiệu về hệ thống được kiểm thử

#### Tổng quan kiến trúc
- **Backend (`quan_ly_van_hanh_bat_dong_san_backend`):** Java 22, Spring Boot 4.1.1, Spring Security (Session JDBC + OAuth2 + CSRF), Spring Data JPA, PostgreSQL + Flyway, Caffeine Cache, Apache POI/PDFBox/XDocReport, ZXing (VietQR).
- **Frontend (`quan_ly_van_hanh_bat_dong_san_frontend`):** React 19, TypeScript 6, Vite 8, kiến trúc SPA giao tiếp REST API kèm bảo vệ CSRF và phiên đăng nhập.
- **Triển khai & CI/CD:** Jenkins trên AWS EC2 (tích hợp Gitleaks, SonarQube, Trivy), Backend chạy Docker trên AWS ECS Fargate (`api.rentops.cloud`), Frontend triển khai trên AWS Amplify.

#### Hiện trạng Baseline (đo thực tế tại mốc T1 — 08/12/2026)
- **Backend:** Đã có 116 file test (115 file đang chạy với **1.418/1.418 test pass**, 1 test benchmark skip có chủ đích, 1 file `ProvisionalChargeServiceIntegrationTest` đang bị loại trừ trong `pom.xml`). Độ phủ dòng lệnh JaCoCo trên mô-đun cốt lõi đạt **64,1%** (cần bổ sung thêm ~5,9% để vượt ngưỡng ≥ 70%).
- **Frontend:** Đã có 88 file Vitest (**86/88 file pass**, ~1.102/1.104 test pass, còn 2 lỗi thật cần sửa ở `cancelDepositModal.test.tsx` và `depositContractRouting.test.tsx`) + **28 script E2E Puppeteer**. Chưa cài plugin đo coverage (`@vitest/coverage-v8`) và `Jenkinsfile` đang dùng `npm test || true`.

#### Trọng tâm nhiệm vụ kiểm thử
Ưu tiên cao nhất cho các luồng có rủi ro tài chính, toàn vẹn dữ liệu và phân quyền: **Xác thực/RBAC**, **Hợp đồng & Chuyển trạng thái phòng**, **Ghi chỉ số điện/nước**, **Tính & Phát hành hóa đơn**, **Thanh toán VietQR & Duyệt chứng từ (UC46)**, **Sổ quỹ & Sổ tiền cọc**.

---

## 2. CHIẾN LƯỢC KIỂM THỬ

### 2.1 Kiến trúc 5 tầng kiểm thử

| Tầng | Tên tầng | Phạm vi & Mục tiêu | Công cụ chính | Hình thức |
|---|---|---|---|---|
| **Tầng 1** | **Unit Test** | Kiểm tra logic nghiệp vụ độc lập, tính toán hóa đơn/chỉ số/thu chi, validation, hooks, utils | JUnit 5 + Mockito (BE); Vitest 5 (FE) | **Tự động 100%** (chạy trên CI) |
| **Tầng 2** | **Integration Test** | Kiểm tra tương tác Service ↔ Repository ↔ PostgreSQL/H2 + Flyway migration; tương tác React Component ↔ Hook ↔ State | Spring Boot Test + Testcontainers/H2 (BE); React Testing Library + jsdom (FE) | **Tự động 100%** (chạy trên CI) |
| **Tầng 3** | **API / Contract Test** | Kiểm tra REST endpoint, HTTP status, payload JSON, CSRF, phân quyền RBAC (`ADMIN`/`HOST`/`CUSTOMER`), xử lý lỗi chuẩn | Spring MockMvc / WebMvcTest + Spring Security Test (BE) | **Tự động 100%** (chạy trên CI) |
| **Tầng 4** | **E2E / UI Test** | Kiểm tra luồng nghiệp vụ đầu-cuối trên trình duyệt thật (điều hướng, modal, form validation, tải dữ liệu, xử lý lỗi phiên) | Puppeteer (`tests/browser/*.mjs` + `run-all-e2e.mjs`) | **Tự động hóa** + kiểm thử chấp nhận thủ công (UAT) cho ca trực quan |
| **Tầng 5** | **Non-Functional Test** | Kiểm tra **Bảo mật** (lộ secret, lỗ hổng thư viện/image, SAST code quality) và **Hiệu năng/Chịu tải API** (latency p95, tỉ lệ lỗi dưới tải) | Gitleaks, Trivy, SonarQube (CI); **k6** (`smoke-test.js`, `load-test.js`) | **Tự động hóa** (CI + kịch bản k6 có ngưỡng SLO) |

- **Mục tiêu tỉ lệ tự động hóa:** Tổng số Test Case tự động hóa / Tổng số Test Case trong `RTM.md` **≥ 70%** (dự kiến thực tế đạt **85–90%** nhờ bộ test tự động hiện có).

### 2.2 Các kiểu kiểm thử và kỹ thuật thiết kế Test Case

#### Các kiểu kiểm thử áp dụng
- **Kiểm thử chức năng (Functional Testing):** Đối chiếu trực tiếp với đặc tả Use Case và Acceptance Criteria.
- **Kiểm thử chu trình nghiệp vụ (Business Cycle Testing):** Kiểm tra toàn bộ vòng đời từ tạo phòng → ký cọc → ký thuê → ghi chỉ số → lập/phát hành hóa đơn → duyệt thanh toán → ghi sổ quỹ.
- **Kiểm thử tính toàn vẹn dữ liệu & CSDL (Data & Database Integrity):** Ràng buộc khóa ngoại, unique constraint, Flyway migration, optimistic locking / version concurrency.
- **Kiểm thử bảo mật & kiểm soát truy cập (Security & Access Control):** Xác thực phiên, CSRF token, cô lập dữ liệu giữa các Host (tenant isolation), phân quyền `ADMIN`/`HOST`/`CUSTOMER`, quét secret/SAST/CVE.
- **Kiểm thử giao diện người dùng (UI Testing):** Hiển thị trạng thái loading/empty/error, khóa double-submit, khôi phục bản nháp, keyboard/modal focus.
- **Kiểm thử hiệu năng & chịu tải (Performance & Load Testing):** Smoke test (1–5 VUs) và Load test (20–50 VUs) trên các API cốt lõi bằng k6 với ngưỡng `http_req_failed < 1%` và `p(95) < 500ms`.
- **Kiểm thử hồi quy (Regression Testing):** Mọi bug được sửa phải có test case tự động tương ứng tái hiện lỗi trước khi đóng issue.

#### Kỹ thuật thiết kế Test Case (Kết hợp Hộp đen + Hộp trắng)
- **Kiểm thử hộp đen (Black-box — ghi nhận trong `BLACKBOX_TEST_DESIGN.md` & `RTM.md`):**
  - **Phân hoạch tương đương (EP):** Phân chia dữ liệu đầu vào thành lớp hợp lệ (**Happy**) và lớp không hợp lệ (**Negative**).
  - **Phân tích giá trị biên (BVA):** Thiết kế ca biên (`min-1, min, max, max+1`) cho chỉ số điện/nước, số tiền thanh toán, hạn mức cọc, khoảng thời gian hợp đồng.
  - **Chuyển trạng thái (State Transition):** Kiểm tra cả chuyển trạng thái hợp lệ và bất hợp lệ trên vòng đời Hợp đồng, Hóa đơn, Chứng từ thanh toán.
- **Kiểm thử hộp trắng (White-box):**
  - Sử dụng báo cáo **JaCoCo** (BE) và **Vitest V8** (FE) để phát hiện dòng lệnh/nhánh `if-else` chưa được phủ và bổ sung test cho đến khi mô-đun cốt lõi đạt **≥ 70% Line Coverage**.

### 2.3 Tiêu chí Vào / Tạm dừng / Ra (Entry, Suspension & Exit Criteria)

| Loại tiêu chí | Điều kiện bắt buộc |
|---|---|
| **Entry Criteria (Tiêu chí vào)** | - Mã nguồn biên dịch sạch (`./mvnw test-compile`, `npm run build`).<br>- Flyway migration chạy sạch trên môi trường test.<br>- Đặc tả UC/AC đã được chốt và môi trường test (JDK 22/25, Node 24, Docker/H2) sẵn sàng. |
| **Suspension / Resumption (Tạm dừng / Tiếp tục)** | - **Tạm dừng** kiểm thử một phân hệ khi gặp lỗi **Blocker** (không build được, không đăng nhập được, migration lỗi) hoặc môi trường CI/DB ngừng hoạt động.<br>- **Tiếp tục** ngay sau khi lỗi Blocker được khắc phục và pass smoke test. |
| **Exit Criteria (Tiêu chí nghiệm thu — Rubric TC2.5)** | 1. Triển khai và có bằng chứng chạy thực tế **≥ 4 tầng kiểm thử** (mục tiêu đủ 5 tầng).<br>2. Line Coverage mô-đun cốt lõi **≥ 70%** trên cả Backend (JaCoCo) và Frontend (Vitest V8).<br>3. Tỉ lệ test case tự động hóa trong `RTM.md` **≥ 70%**, truy vết 100% UC cốt lõi tới AC (đủ happy/negative/boundary).<br>4. **100% test pass** ở lần chạy CI Jenkins cuối cùng (0 failed, 0 excluded bất thường).<br>5. **0 defect mức Critical/Blocker** còn mở trên GitHub Issues tại thời điểm bảo vệ; các lỗi đã sửa đều có regression test. |

### 2.4 Công cụ kiểm thử

| Mục đích | Tên công cụ | Nhà cung cấp / Cộng đồng | Phiên bản |
|---|---|---|---|
| Unit / Integration / API Test (Backend) | JUnit 5, Mockito, Spring Boot Test, MockMvc, Testcontainers, H2 | JUnit / Spring / Testcontainers | Spring Boot 4.1.1 |
| Unit / Component Test (Frontend) | Vitest, React Testing Library, jsdom | Vitest / Testing Library | Vitest 5.0.5 |
| Đo độ phủ mã nguồn (Coverage) | JaCoCo Maven Plugin (BE), `@vitest/coverage-v8` (FE) | JaCoCo / Vitest | JaCoCo 0.8.13 / V8 |
| Kiểm thử E2E / Trình duyệt | Puppeteer (`puppeteer-core`) | Google Chrome | 25.16.0 |
| Kiểm thử Hiệu năng / Chịu tải | k6 | Grafana Labs | Latest CLI |
| Kiểm thử Bảo mật (DevSecOps) | Gitleaks (Secret), Trivy (CVE/Container), SonarQube (SAST) | Open Source / SonarSource | Tích hợp Jenkins |
| CI/CD & Lưu trữ báo cáo | Jenkins Pipeline (`Jenkinsfile` BE & FE) | Jenkins | Chạy trên AWS EC2 |
| Thiết kế Test Plan, RTM & Bug Tracking | Markdown (`docs/testing/*.md`) & GitHub Issues + Labels | GitHub | Repo dự án |

---

## 3. TÀI NGUYÊN

### 3.1 Nguồn lực

| Vai trò | Nhân sự | Số lượng | Trách nhiệm chính |
|---|---|---:|---|
| **Test Lead & Backend QA** | Sinh viên `23110110` | 1 | Lập `TEST_PLAN.md`, `RTM.md`; rà soát tiêu chí Entry/Exit; viết/bổ sung test Backend (Unit, Integration, API), cấu hình JaCoCo ≥ 70%, k6 performance test và tổng hợp báo cáo nghiệm thu. |
| **Frontend QA & DevSecOps** | Sinh viên `23110078` | 1 | Thiết kế test case hộp đen (`BLACKBOX_TEST_DESIGN.md`); sửa & bổ sung Vitest Frontend, cấu hình `@vitest/coverage-v8` ≥ 70%, chuẩn hóa runner 28 kịch bản E2E Puppeteer, cấu hình Jenkins CI & quản lý Bug Tracker trên GitHub Issues. |

### 3.2 Môi trường kiểm thử

| STT | Môi trường | Thông số kỹ thuật | Ghi chú sử dụng |
|---|---|---|---|
| 1 | **Local Dev / QA** | Windows 11, OpenJDK 25 (target Java 22), Node.js v24.20, H2/PostgreSQL Docker | Chạy độc lập từng bộ BE hoặc FE (tránh chạy song song gây tràn RAM) |
| 2 | **CI/CD Server (Jenkins)** | AWS EC2 `t3.xlarge` (4 vCPU, 16 GB RAM), Java 22, Node.js, Docker, SonarQube (`:9000`), Gitleaks, Trivy | Tự động chạy build, test 100% pass, quét bảo mật và lưu trữ (archive) artifacts |
| 3 | **Staging / Production** | Backend: AWS ECS Fargate (`https://api.rentops.cloud`, Desired Count = 2); Frontend: AWS Amplify; DB: PostgreSQL | Dùng cho kiểm thử Smoke/Load k6 (trên staging/local) và kiểm thử chấp nhận UAT |

---

## 4. CÁC MỐC KIỂM THỬ (TEST MILESTONES)

| Mốc | Đầu mục công việc | Nỗ lực ước tính | Phụ thuộc | Tiêu chí hoàn thành |
|---|---|---:|---|---|
| **M1 (T1)** | Đo baseline BE & FE hiện tại | 0.5 ngày | Không | Có số liệu pass/fail & JaCoCo baseline (**Đã hoàn tất 08/12/2026**) |
| **M2 (T2–T3)** | Soạn `TEST_PLAN.md`, `BLACKBOX_TEST_DESIGN.md` & `RTM.md` | 1.5 ngày | M1 | Đủ 5 tầng, bảng EP/BVA/State, tỉ lệ automation ≥ 70% |
| **M3 (T4–T5)** | Bổ sung test & bật Coverage Gate ≥ 70% (BE JaCoCo & FE Vitest V8) | 2.5 ngày | M1 | BE & FE pass 100%, core line coverage ≥ 70%, bỏ excluded test |
| **M4 (T6–T7)** | Chuẩn hóa runner E2E Puppeteer & kịch bản hiệu năng k6 | 1.5 ngày | M3 | E2E summary report pass; k6 smoke & load đạt ngưỡng SLO |
| **M5 (T8–T9)** | Siết chặt Jenkins CI (100% pass + artifacts) & thiết lập GitHub Bug Tracker | 1.0 ngày | M3 | CI build xanh 100%, 0 Critical/Blocker Open, có regression test |
| **M6 (Phase X)** | Tổng nghiệm thu & đóng gói hồ sơ minh chứng bảo vệ | 0.5 ngày | M2–M5 | Đạt 100% checklist TC2.5 |

---

## 5. CÁC TÀI LIỆU, BÁO CÁO KIỂM THỬ CẦN CÓ

| STT | Tên tài liệu / Báo cáo | Đường dẫn / Nơi lưu trữ | Mục đích & Minh chứng Rubric | Người thực hiện |
|---|---|---|---|---|
| 1 | **Kế hoạch kiểm thử (Test Plan)** | `docs/testing/TEST_PLAN.md` | Chiến lược 5 tầng, phạm vi, Entry/Exit, rủi ro | Test Lead |
| 2 | **Thiết kế Test Case hộp đen** | `docs/testing/BLACKBOX_TEST_DESIGN.md` | Chứng minh áp dụng EP, BVA, State Transition (ca âm & ca biên) | QA / Dev |
| 3 | **Ma trận truy vết (RTM)** | `docs/testing/RTM.md` | Truy vết UC/AC → TC → mã nguồn test; thống kê **≥ 70% automation** | Test Lead |
| 4 | **Quy trình Bug & Bug Tracker** | `docs/testing/BUG_LIFECYCLE.md` + GitHub Issues | Chứng minh vòng đời lỗi, regression test & **0 Critical/Blocker** | QA / Dev |
| 5 | **Báo cáo Coverage Backend** | `target/site/jacoco/index.html` & `jacoco.xml` (Jenkins Artifact) | Chứng minh Line Coverage mô-đun cốt lõi BE **≥ 70%** | Backend QA |
| 6 | **Báo cáo Coverage Frontend** | `coverage/index.html` & `lcov.info` (Jenkins Artifact) | Chứng minh Line Coverage mô-đun cốt lõi FE **≥ 70%** | Frontend QA |
| 7 | **Báo cáo E2E & Hiệu năng** | `reports/e2e-summary.md` & `tests/performance/*` | Minh chứng Tầng 4 (Puppeteer) và Tầng 5 (k6 SLO) | QA / Dev |
| 8 | **Log CI & Báo cáo Bảo mật** | Jenkins Build Console + Artifacts (`gitleaks`, `trivy`, SonarQube) | Chứng minh **100% test pass** lần chạy CI cuối & kiểm thử bảo mật | DevSecOps |

---

## 6. ĐÁNH GIÁ RỦI RO VÀ KẾ HOẠCH GIẢM THIỂU

| Nhóm rủi ro | Mô tả rủi ro cụ thể trong RentOps | Mức độ | Kế hoạch giảm thiểu & Xử lý |
|---|---|---|---|
| **1. Sửa lỗi & Hồi quy** | Sửa logic ở một UC (ví dụ: thêm tính năng hoàn cọc UC59) làm hỏng test hoặc nghiệp vụ của UC cũ (như đã thấy ở `cancelDepositModal.test.tsx`). | Cao | Bắt buộc chạy toàn bộ bộ test tự động trước khi merge; mọi bug được sửa phải bổ sung **regression test** và re-test các UC liên quan. |
| **2. Môi trường & Tài nguyên** | Chạy song song Maven (1.418 test) và Vitest (1.104 test) trên máy cục bộ gây tràn RAM (OOM) làm crash worker giả tạo; hoặc thiếu khóa JWT SSM trên môi trường mới. | Trung bình | Tách chạy tuần tự trên máy local; cấu hình heap hợp lý (`-Xmx1792m`, `maxWorkers: 2`) và chạy CI trên EC2 `t3.xlarge` (16 GB RAM); chuẩn hóa sẵn khóa test tại `src/test/resources/keys/`. |
| **3. Nhân sự** | Nhóm chỉ có 2 thành viên vừa phát triển vừa kiểm thử (kiêm nhiệm Dev & QA), dễ bỏ sót góc nhìn người dùng cuối. | Trung bình | Áp dụng kiểm thử chéo (người không viết tính năng chịu trách nhiệm review test case hộp đen EP/BVA và kiểm thử UAT cho tính năng đó). |
| **4. Công cụ & Dịch vụ ngoài** | Bộ test phụ thuộc dịch vụ ngoài (Google OAuth, Brevo email, BankHub, S3) có thể gây flaky test; hoặc lệnh `npm test \|\| true` trên Jenkins che giấu lỗi thật. | Cao | Cô lập hoàn toàn dịch vụ ngoài bằng `FakeOidcProvider`, stub/mock và profile `isolated-test`; gỡ bỏ `\|\| true` trên `Jenkinsfile` để fail-fast ngay khi có test lỗi. |
| **5. Thời gian** | Khối lượng 90+ UC lớn, nếu viết tài liệu kiểm thử thủ công cho toàn bộ UC sẽ không kịp tiến độ bảo vệ. | Cao | Tập trung thiết kế hộp đen chuyên sâu cho 8–12 UC cốt lõi có rủi ro tài chính/phân quyền cao nhất, kết hợp tận dụng 200+ file test tự động sẵn có và chỉ viết bù ở top class hổng coverage. |
