# QUY TRÌNH QUẢN LÝ LỖI & KIỂM THỬ HỒI QUY (BUG LIFECYCLE & REGRESSION)

> **Dự án:** Hệ thống Quản lý Vận hành Bất động sản Cho thuê (**RentOps**)  
> **Bug Tracker:** GitHub Issues trên 2 repository chính thức:  
> - Backend: `chishiya2309/QuanLyVanHanhBatDongSan_Backend`  
> - Frontend: `chishiya2309/QuanLyVanHanhBatDongSan_Frontend`  
> **Rubric mục tiêu:** TC2.5 — *0 defect mức Critical/Blocker còn tồn tại vào thời điểm bảo vệ; có bug tracker với vòng đời lỗi và regression test.*  
> **Tài liệu liên quan:** [TEST_PLAN.md](./TEST_PLAN.md) · [BLACKBOX_TEST_DESIGN.md](./BLACKBOX_TEST_DESIGN.md) · [RTM.md](./RTM.md)

---

## 1. Sơ đồ Vòng đời Lỗi (Defect Lifecycle)

```mermaid
stateDiagram-v2
    [*] --> New : QA/Dev tạo Issue theo bug_report.yml (status:open)
    New --> Triaged : Tech Lead phân loại Severity (blocker/critical/major/minor)
    Triaged --> InProgress : Dev nhận xử lý (status:in-progress)
    InProgress --> Fixed : Tạo PR/Commit vá lỗi + bổ sung Regression Test (status:fixed + type:regression)
    Fixed --> Verified : QA tái kiểm + CI Jenkins PASS 100% (status:verified)
    Fixed --> InProgress : Tái kiểm không đạt (Reopened)
    Verified --> Closed : Đóng Issue kèm link Commit/PR & Regression Test
    Closed --> [*]
```

---

## 2. Phân loại Mức độ nghiêm trọng (Severity) & Bộ 9 Nhãn chuẩn

| Nhãn GitHub | Màu hex | Phân loại | Ý nghĩa & SLA xử lý |
|---|---|---|---|
| `severity:blocker` | `#B60205` | Severity | Chặn hoàn toàn luồng nghiệp vụ chính, hỏng build CI/CD, hoặc gây mất/hỏng dữ liệu. **Xử lý ngay (0 open khi bảo vệ).** |
| `severity:critical` | `#D93F0B` | Severity | Sai lệch tính toán tài chính/công nợ, lỗ hổng phân quyền/bảo mật, hoặc bỏ sót kiểm thử tích hợp lõi. **Xử lý trong 24h (0 open khi bảo vệ).** |
| `severity:major` | `#FBCA04` | Severity | Lỗi chức năng/UX nghiêm trọng (mất thông báo phản hồi, lỗi modal) nhưng có workaround. **Xử lý trong sprint.** |
| `severity:minor` | `#0E8A16` | Severity | Lỗi hiển thị nhỏ, chính tả, khoảng cách CSS không ảnh hưởng nghiệp vụ. |
| `status:open` | `#EDEDED` | Status | Lỗi mới tạo, đang chờ phân loại. |
| `status:in-progress` | `#1D76DB` | Status | Dev đang phân tích nguyên nhân gốc rễ và viết bản vá. |
| `status:fixed` | `#5319E7` | Status | Đã có commit/PR vá lỗi kèm Regression Test, chờ QA xác nhận. |
| `status:verified` | `#0E8A16` | Status | QA & Jenkins CI đã xác minh pass 100%, sẵn sàng đóng. |
| `type:regression` | `#0052CC` | Type | Issue đã gắn kèm bài test hồi quy tự động chống tái diễn lỗi. |

---

## 3. Quy trình Regression Test bắt buộc (Definition of Done)

Một Bug Issue **chỉ được phép chuyển sang `status:verified` và `Closed`** khi thỏa mãn đồng thời 4 điều kiện:
1. **Tái hiện được lỗi (RED):** Viết unit/integration/component test tái hiện chính xác lỗi (fail trước khi vá).
2. **Sửa đúng nguyên nhân gốc rễ (GREEN):** Sửa mã nguồn và kiểm chứng bài test vừa viết chuyển sang PASS.
3. **Truy vết ngược về RTM:** Gắn mã `TC ID` (nếu có) và gắn link Commit/PR + đường dẫn file test hồi quy vào phần bình luận đóng Issue.
4. **Không gây hồi quy chéo:** Toàn bộ bộ test tự động liên quan (`./mvnw -B verify` cho BE hoặc `npm run test:coverage` cho FE) đạt **100% pass** và giữ vững coverage **≥ 70%**.

---

## 4. Nhật ký 5 Lỗi thực tế đã phát hiện, khắc phục & kiểm thử hồi quy (T1–T8)

| Mã lỗi | Repo | Severity | Use Case / AC | Mô tả lỗi & Nguyên nhân gốc rễ | Commit Fix | Regression Test đã bổ sung / khôi phục | Trạng thái |
|---|---|---|---|---|---|---|---|
| **BUG-BE-01** | Backend | `severity:critical` | UC39 / UC48 / UC49 (`AC-UC48-01`) | `ProvisionalChargeServiceIntegrationTest` bị loại trừ trong cấu hình Surefire (`pom.xml`), khiến 40 ca kiểm thử tích hợp tính phí tạm tính không chạy trên CI | `553a773` (PR #120) | `src/test/java/.../provisional/service/ProvisionalChargeServiceIntegrationTest.java` (**40/40 pass** với Embedded PostgreSQL 18) | **Verified / Closed** |
| **BUG-BE-02** | Backend | `severity:critical` | UC13 (`UC13_EXC_006`, `AC-UC13-04`) | Nguy cơ tạo/cập nhật phòng và tầng trên tòa nhà đã chuyển `INACTIVE` hoặc không còn khả dụng trong quá trình thao tác | `553a773` (PR #120) | `src/test/java/.../service/impl/RoomAndFloorInactiveBuildingTest.java` & `PropertyHostServicesTest.java` | **Verified / Closed** |
| **BUG-BE-03** | Backend | `severity:critical` | UC46 (`AC-UC46-01`, `AC-UC46-04`) | Đảm bảo minh chứng thanh toán có OCR khớp số tiền vẫn bắt buộc giữ trạng thái `PENDING_HOST_REVIEW` chờ Host duyệt 1 chạm, không tự động gạch nợ bỏ qua Host | `553a773` (PR #120) | `src/test/java/.../uc45/PaymentProofServiceImplTest.java` & `uc46/PaymentProofApprovalServiceImplTest.java` | **Verified / Closed** |
| **BUG-FE-01** | Frontend | `severity:major` | UC10 / UC11 / UC12 (`AC-UC13-01`) | `PropertiesPage.tsx` gọi `loadData()` tự động xóa `setBanner(null)` ngay sau khi gọi `setBanner({ kind: 'success', ... })`, khiến người dùng không thấy thông báo thành công sau khi tạo/sửa/ngừng/kích hoạt khu vực & tòa nhà (8 test fail) | `7be9b85` (PR #105) | `tests/propertyLifecycle.test.tsx` (**31/31 pass**) | **Verified / Closed** |
| **BUG-FE-02** | Frontend | `severity:major` | UC24 / UC25 (`AC-UC24-04`, `AC-UC25-01`) | Sai lệch chữ ký tham số hoàn cọc UC59 ở `cancelDepositModal` và lỗi đóng modal tạo hợp đồng đặt cọc ở `depositContractRouting` | `3ae6e60` (PR #105) | `tests/cancelDepositModal.test.tsx` & `tests/depositContractRouting.test.tsx` (**100% pass**) | **Verified / Closed** |

---

## 5. Xác minh tiêu chí Bảo vệ (0 Blocker / Critical Open)

### 5.1 Bộ lọc kiểm tra trực tiếp trên GitHub Issues
- **Backend:** `https://github.com/chishiya2309/QuanLyVanHanhBatDongSan_Backend/issues?q=is%3Aissue+is%3Aopen+label%3Aseverity%3Ablocker%2Cseverity%3Acritical` → **0 kết quả**
- **Frontend:** `https://github.com/chishiya2309/QuanLyVanHanhBatDongSan_Frontend/issues?q=is%3Aissue+is%3Aopen+label%3Aseverity%3Ablocker%2Cseverity%3Acritical` → **0 kết quả**

### 5.2 Đồng bộ tự động 9 Labels & 5 Issues lên GitHub
Sử dụng script [sync_github_issues.ps1](./scripts/sync_github_issues.ps1) (dùng GitHub REST API, không cần cài `gh` CLI):

```powershell
# Kiểm tra trước (không gọi API)
.\docs\testing\scripts\sync_github_issues.ps1 -DryRun

# Chạy thật (cần Personal Access Token có quyền repo/issues)
$env:GITHUB_TOKEN = "<your-github-pat>"
.\docs\testing\scripts\sync_github_issues.ps1
```
