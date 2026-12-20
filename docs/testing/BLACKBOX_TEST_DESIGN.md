# THIẾT KẾ TEST CASE HỘP ĐEN (BLACK-BOX TEST DESIGN) — RENTOPS

> **Dự án:** Hệ thống Quản lý Vận hành Bất động sản Cho thuê (**RentOps**)  
> **Tiêu chuẩn áp dụng:** ISTQB Foundation Level (EP, BVA, State Transition) · Rubric **TC2.5 — Kiểm thử phần mềm**  
> **Tài liệu liên quan:** [TEST_PLAN.md](./TEST_PLAN.md) · [RTM.md](./RTM.md) · [extract_blackbox_rtm.py](./scripts/extract_blackbox_rtm.py)  
> **Phiên bản:** v1.0 · **Ngày cập nhật:** 20/12/2026

---

## 1. Phương pháp luận & Quy ước mã hóa Test Case

### 1.1 Ba kỹ thuật kiểm thử hộp đen áp dụng
Để chứng minh độ bao phủ đầy đủ cả **ca chuẩn (Happy Path)**, **ca âm (Negative Path)** và **ca biên (Boundary Value)** theo yêu cầu Rubric TC2.5, tài liệu chuẩn hóa toàn bộ bộ test hộp đen của **15 Use Case cốt lõi** theo 3 kỹ thuật ISTQB:

1. **Phân hoạch tương đương — Equivalence Partitioning (EP):**
   - Chia miền dữ liệu đầu vào/điều kiện nghiệp vụ thành các **lớp hợp lệ (Valid Partition)** và **lớp không hợp lệ (Invalid Partition)**, chọn đại diện kiểm thử sao cho mỗi lớp được kiểm tra tối thiểu 1 lần.
2. **Phân tích giá trị biên — Boundary Value Analysis (BVA):**
   - Tập trung kiểm tra các mốc ranh giới dễ phát sinh lỗi off-by-one: `min - 1`, `min`, `max`, `max + 1` (ví dụ: chỉ số công tơ `newReading < oldReading`, `== oldReading`, `> oldReading`; số tiền thanh toán `0`, `1 VND`, `remainingBalance - 1`, `remainingBalance`, `remainingBalance + 1`; mốc ngày hợp đồng; hạn mức phòng gói thuê bao UC86).
3. **Kiểm thử chuyển trạng thái — State Transition Testing (STATE):**
   - Mô hình hóa vòng đời thực thể bằng máy trạng thái hữu hạn (FSM), kiểm thử cả các **chuyển trạng thái hợp lệ (Valid Transitions)** lẫn **chuyển trạng thái bất hợp lệ/xung đột đồng thời (Invalid Transitions)** (ví dụ: hủy cọc đã chuyển đổi, duyệt lại biên lai đã duyệt, gạch nợ hóa đơn đã tất toán).

### 1.2 Quy ước mã hóa TC ID & Gắn thẻ vào mã nguồn test (Áp dụng cho T4–T5)
Các workbook Excel của nhóm đã sử dụng cấu trúc mã chuẩn `UC<XX>_<NHÓM>_<STT>`, trong đó hậu tố nhóm ánh xạ trực tiếp sang kỹ thuật & phân loại hộp đen:

| Hậu tố mã Excel | Ý nghĩa nhóm kiểm thử | Ánh xạ kỹ thuật chính | Loại kịch bản |
|---|---|---|---|
| `FUNC` | Luồng chính & nghiệp vụ cốt lõi | `EP` / `STATE` | `Happy` |
| `ALT` | Luồng thay thế hợp lệ (bộ lọc, sửa, partial/overpay, batch) | `EP` / `STATE` | `Happy` / `Boundary` |
| `VAL` | Kiểm tra hợp lệ dữ liệu, định dạng & giá trị biên | `BVA` / `EP` | `Boundary` / `Negative` |
| `EXC` | Luồng ngoại lệ, trạng thái cấm, lỗi hệ thống/rollback | `STATE` / `EP` | `Negative` |
| `CONC` | Xung đột đồng thời (optimistic lock, double submit) | `STATE` | `Negative` |
| `SEC` | Phân quyền RBAC, cô lập dữ liệu Host/Tenant, chống IDOR | `EP` | `Negative` |
| `UX` | Hiển thị UI, thông báo lỗi, responsive, trải nghiệm người dùng | `EP` | `Happy` / `Negative` |

**Quy ước gắn mã TC ID khi viết hoặc cập nhật test tự động ở T4 (Backend) & T5 (Frontend):**
- **Backend (JUnit 5 — `@DisplayName`):**
  ```java
  @Test
  @DisplayName("UC46_VAL_002 [BVA][Boundary] Partial payment at remainingBalance - 1 keeps invoice PARTIALLY_PAID")
  void approveProof_partialPaymentUpperBoundary() { ... }
  ```
- **Frontend (Vitest / RTL — `it(...)`):**
  ```ts
  it('UC24_VAL_001 [BVA][Negative] rejects deposit amount <= 0 on create modal', async () => { ... });
  ```

---

## 2. Tổng hợp phạm vi 15 Use Case cốt lõi

Số liệu dưới đây được trích xuất tự động 100% từ 6 file Excel gốc bằng script `extract_blackbox_rtm.py --extract --verify` (`0` sheet lỗi) kết hợp bộ **18 TC thiết kế mới cho UC46**:

| STT | UC ID | Tên chức năng (Phân hệ) | Nguồn thiết kế | Tổng TC | Phân bố nhóm (`FUNC/ALT/VAL/EXC/CONC/SEC/UX`) | Kết quả chạy thủ công hiện tại |
|---:|---|---|---|---:|---|---|
| 1 | **UC02** | Đăng nhập & Quản lý phiên (Auth/RBAC) | `Kiểm thử hộp đen.xlsx` | **20** | `4 / 3 / 4 / 6 / 0 / 2 / 1` | 19 Pass · 1 Not Run |
| 2 | **UC13** | Khai báo phòng và tầng (+UC86 gói thuê bao) | `Kiểm thử hộp đen.xlsx` + `UC13_Testcases...xlsx`\* | **68** | `10 / 10 / 12 / 18 / 4 / 4 / 10` | 53 Pass · **3 Fail** · 12 Not Run |
| 3 | **UC24** | Lập & cập nhật hợp đồng đặt cọc (+UC16) | `UC24_Testcases...xlsx` | **56** | `9 / 10 / 9 / 11 / 4 / 4 / 9` | 56 Not Run |
| 4 | **UC25** | Hủy đặt cọc (+UC16, +UC59) | `UC25_Testcases...xlsx` | **44** | `8 / 4 / 6 / 9 / 4 / 4 / 9` | 44 Not Run |
| 5 | **UC27** | Lập & cập nhật hợp đồng thuê (+UC16) | `UC27_Testcases...xlsx` | **58** | `10 / 11 / 9 / 11 / 4 / 4 / 9` | 58 Not Run |
| 6 | **UC31** | Thanh lý hợp đồng thuê (+UC16) | `UC31_Testcases...xlsx` | **56** | `12 / 4 / 9 / 11 / 5 / 5 / 10` | 56 Not Run |
| 7 | **UC37** | Ghi & kiểm tra chỉ số điện/nước theo kỳ | `Kiểm thử hộp đen.xlsx` | **19** | `6 / 5 / 4 / 2 / 0 / 1 / 1` | 10 Pass · **1 Fail** · 8 Not Run |
| 8 | **UC44** | Ghi nhận thanh toán thủ công | `Kiểm thử hộp đen.xlsx` | **20** | `5 / 6 / 4 / 4 / 0 / 0 / 1` | 20 Not Run |
| 9 | **UC46** | Duyệt biên lai chuyển khoản 1 chạm & gạch nợ | **Thiết kế mới tại Mục 3.7** | **18** | `3 / 4 / 5 / 3 / 1 / 1 / 1` | *(Đã có BE/FE/E2E auto)* |
| 10 | **UC48** | Lập hóa đơn nháp theo kỳ | `Kiểm thử hộp đen.xlsx` | **20** | `6 / 7 / 3 / 3 / 0 / 0 / 1` | 20 Not Run |
| 11 | **UC49** | Điều chỉnh hóa đơn nháp | `Kiểm thử hộp đen.xlsx` | **20** | `7 / 9 / 0 / 3 / 0 / 1 / 0` | 20 Not Run |
| 12 | **UC50** | Phát hành hóa đơn | `Kiểm thử hộp đen.xlsx` | **20** | `6 / 8 / 0 / 5 / 0 / 1 / 0` | 20 Not Run |
| 13 | **UC57** | Ghi nhận giao dịch thu/chi thủ công sổ quỹ | `Kiểm thử hộp đen.xlsx` | **20** | `5 / 6 / 4 / 3 / 0 / 1 / 1` | 20 Not Run |
| 14 | **UC61** | Gửi thông báo phát hành hóa đơn | `Kiểm thử hộp đen.xlsx` | **20** | `7 / 6 / 0 / 5 / 0 / 1 / 1` | 20 Not Run |
| 15 | **UC74** | Phân tích doanh thu, chi phí, lời lỗ | `Kiểm thử hộp đen.xlsx` | **20** | `7 / 9 / 2 / 0 / 0 / 1 / 1` | 20 Not Run |
| | **TỔNG** | **15 Use Case cốt lõi (7 phân hệ)** | **6 file Excel + UC46 mới** | **479** | **`111 / 102 / 66 / 94 / 22 / 30 / 54`** | **82 Pass · 4 Fail · 375 Not Run (+18 UC46)** |

> \* **Đối chiếu chênh lệch `UC13` (64 vs 68 TCs):** File tổng `Kiểm thử hộp đen.xlsx` chứa 64 sheet `UC13`, còn file tách riêng `UC13_Testcases_Khai_Bao_Phong_Va_Tang.xlsx` chứa đầy đủ **68 sheet** (+4 TC bổ sung: `UC13_FUNC_010`, `UC13_EXC_018`, `UC13_CONC_003`, `UC13_CONC_004`). Bộ chuẩn hợp nhất trong T3 giữ nguyên trạng thái thực thi từ file tổng và gộp đủ 4 TC bổ sung thành **68 TC chuẩn**.

---

## 3. Phân tích kiểm thử hộp đen chi tiết (EP & BVA) cho 15 UC

### 3.1 Phân hệ 1 — Xác thực & Phân quyền (`UC02`)

#### Bảng Phân hoạch tương đương (EP) — `UC02`
| Đầu vào / Điều kiện | Lớp hợp lệ (Valid Partition) | Lớp không hợp lệ (Invalid Partition) | Mã TC đại diện |
|---|---|---|---|
| Tài khoản & Mật khẩu | Admin/Host/Tenant `ACTIVE` đúng username/email + password; Google OIDC hợp lệ | Sai mật khẩu; tài khoản không tồn tại; tài khoản bị khóa (`LOCKED`/`INACTIVE`); bỏ trống username/password | `UC02_FUNC_001..004`, `UC02_EXC_001..004`, `UC02_VAL_001..002` |
| Phiên & Phân quyền (RBAC) | Token/session hợp lệ, điều hướng đúng dashboard theo vai trò | Truy cập trang admin bằng tài khoản Tenant/chưa đăng nhập; cookie hết hạn; brute-force/CSRF | `UC02_ALT_001..003`, `UC02_SEC_001..002` |

#### Bảng Phân tích giá trị biên (BVA) — `UC02`
| Trường / Quy tắc | `min - 1` (Invalid) | `min` (Valid) | `max` (Valid) | `max + 1` (Invalid) | Mã TC đại diện |
|---|---|---|---|---|---|
| Độ dài tên đăng nhập / email | `0` ký tự (rỗng / chỉ khoảng trắng) | `3` ký tự | `100` ký tự | `> 100` ký tự / định dạng email lỗi | `UC02_VAL_001`, `UC02_VAL_003` |
| Số lần đăng nhập sai liên tiếp | — | `1` lần (báo lỗi chung) | Ngưỡng khóa (N lần) | `N + 1` lần (tạm khóa / rate-limit) | `UC02_EXC_005`, `UC02_SEC_001` |

---

### 3.2 Phân hệ 2 — Khai báo Phòng, Tầng & Giới hạn gói (`UC13` + `UC86`)

#### Bảng Phân hoạch tương đương (EP) — `UC13`
| Đầu vào / Điều kiện | Lớp hợp lệ (Valid Partition) | Lớp không hợp lệ (Invalid Partition) | Mã TC đại diện |
|---|---|---|---|
| Thông tin Tầng & Phòng | Tòa nhà `ACTIVE` thuộc Host; mã phòng duy nhất trong tòa nhà; cấp tầng nguyên dương/âm hợp lệ (hầm/trệt/lầu); giá thuê & diện tích `> 0` | Tòa nhà bị xóa/ngừng hoạt động (`INACTIVE`); trùng mã phòng; tên tầng rỗng; cấp tầng không phải số nguyên hoặc trùng cấp tầng; giá/diện tích `≤ 0` | `UC13_FUNC_001..010`, `UC13_EXC_001..018`, `UC13_VAL_001..012` |
| Giới hạn gói thuê bao (UC86) | Số phòng hiện tại `< planMaxRooms` | Số phòng hiện tại `== planMaxRooms` (chặn tạo mới, gợi ý nâng cấp gói) | `UC13_ALT_001..010`, `UC13_EXC_008` |
| Xung đột & Cô lập dữ liệu | Chỉ Host sở hữu tòa nhà được thêm/sửa/xóa | 2 tab cùng tạo mã phòng trùng hoặc vượt quota song song; Host khác truy cập ID tòa nhà (IDOR) | `UC13_CONC_001..004`, `UC13_SEC_001..004` |

#### Bảng Phân tích giá trị biên (BVA) — `UC13`
| Trường / Quy tắc | `min - 1` (Invalid) | `min` (Valid) | `max` (Valid) | `max + 1` (Invalid) | Mã TC đại diện |
|---|---|---|---|---|---|
| Giá thuê cơ bản (`baseRent`) | `-1` hoặc `0` VND | `1,000` VND (hoặc `> 0`) | `999,999,999` VND | Vượt kiểu số / NaN / chuỗi | `UC13_VAL_003`, `UC13_VAL_004` |
| Diện tích (`areaM2`) & Sức chứa (`maxOccupants`) | `area ≤ 0`, `occupants = 0` | `area = 1 m²`, `occupants = 1` | `area = 1000 m²`, `occupants = 20` | Âm / vượt giới hạn DB | `UC13_VAL_005..008` |
| Hạn mức phòng theo gói (`UC86`) | — | `0` phòng | `planMaxRooms - 1` → `planMaxRooms` | `planMaxRooms + 1` (chặn tạo) | `UC13_VAL_011`, `UC13_CONC_003` |

---

### 3.3 Phân hệ 3 — Hợp đồng đặt cọc & Hủy cọc (`UC24`, `UC25` + `UC16`)

#### Bảng Phân hoạch tương đương (EP) — `UC24` & `UC25`
| Use Case | Lớp hợp lệ (Valid Partition) | Lớp không hợp lệ (Invalid Partition) | Mã TC đại diện |
|---|---|---|---|
| **UC24** (Lập/Sửa HĐ đặt cọc) | Phòng đang `VACANT`; khách thuê hợp lệ; số tiền cọc `> 0`; ngày dự kiến nhận phòng `≥ ngày cọc`; lưu thành công đồng bộ phòng sang `RESERVED` (UC16) | Phòng đang `OCCUPIED`/`RESERVED`/`MAINTENANCE`; tiền cọc `≤ 0`; ngày nhận phòng `< ngày cọc`; thiếu CCCD/SĐT khách; sửa HĐ đã `CONVERTED`/`CANCELLED` | `UC24_FUNC_001..009`, `UC24_ALT_001..010`, `UC24_VAL_001..009`, `UC24_EXC_001..011` |
| **UC25** (Hủy đặt cọc) | HĐ cọc đang ở `RESERVED` hoặc `DRAFT`; chọn lý do hủy & phương án xử lý tiền cọc (hoàn cọc `REFUND` / tịch thu `FORFEIT` theo UC59); đồng bộ phòng về `VACANT` | HĐ đã `CONVERTED` (đã thành HĐ thuê) hoặc đã `CANCELLED`; số tiền hoàn `> tiền cọc đã thu`; thiếu lý do hủy; 2 tab hủy đồng thời | `UC25_FUNC_001..008`, `UC25_ALT_001..004`, `UC25_VAL_001..006`, `UC25_EXC_001..009`, `UC25_CONC_001..004` |

#### Bảng Phân tích giá trị biên (BVA) — `UC24` & `UC25`
| Trường / Quy tắc | `min - 1` (Invalid) | `min` (Valid) | `max` (Valid) | `max + 1` (Invalid) | Mã TC đại diện |
|---|---|---|---|---|---|
| Tiền đặt cọc (`depositAmount`) | `0` hoặc `-1` VND | `1` VND (hoặc mức tối thiểu) | Bằng/lớn hơn giá thuê theo thỏa thuận | Vượt giới hạn số học | `UC24_VAL_001..003` |
| Mốc ngày nhận phòng (`expectedMoveInDate`) | `depositDate - 1 ngày` | `== depositDate` | `depositDate + 365 ngày` | Sai định dạng ngày | `UC24_VAL_004..006` |
| Tiền hoàn trả khi hủy cọc (`refundAmount` — UC25) | `-1` VND | `0` VND (tịch thu 100%) | `== depositPaidAmount` (hoàn 100%) | `depositPaidAmount + 1` VND (chặn) | `UC25_VAL_001..004` |

---

### 3.4 Phân hệ 4 — Hợp đồng thuê & Thanh lý (`UC27`, `UC31` + `UC16`)

#### Bảng Phân hoạch tương đương (EP) — `UC27` & `UC31`
| Use Case | Lớp hợp lệ (Valid Partition) | Lớp không hợp lệ (Invalid Partition) | Mã TC đại diện |
|---|---|---|---|
| **UC27** (Lập/Sửa HĐ thuê) | Tạo trực tiếp từ phòng `VACANT` hoặc chuyển đổi từ HĐ đặt cọc `RESERVED`; cấu hình `billingAnchorDay`, tiền thuê, tiền cọc, dịch vụ đi kèm; đồng bộ phòng sang `OCCUPIED` | Phòng đang có HĐ `ACTIVE` khác; `endDate ≤ startDate`; `billingAnchorDay` ngoài `[1..28/31]`; sửa HĐ đã `TERMINATED`; xung đột 2 Host ký cùng phòng | `UC27_FUNC_001..010`, `UC27_ALT_001..011`, `UC27_VAL_001..009`, `UC27_EXC_001..011`, `UC27_CONC_001..004` |
| **UC31** (Thanh lý HĐ thuê) | HĐ đang `ACTIVE`; chốt chỉ số điện/nước cuối, khấu trừ công nợ/hư hại tài sản, quyết toán hoàn/thu thêm cọc; chuyển HĐ sang `TERMINATED` & phòng về `VACANT` | Thanh lý HĐ đang `DRAFT` hoặc đã `TERMINATED`; ngày thanh lý `< ngày bắt đầu HĐ`; khấu trừ âm; còn hóa đơn chờ xử lý chưa đối soát; thanh lý trùng 2 phiên | `UC31_FUNC_001..012`, `UC31_ALT_001..004`, `UC31_VAL_001..009`, `UC31_EXC_001..011`, `UC31_CONC_001..005` |

#### Bảng Phân tích giá trị biên (BVA) — `UC27` & `UC31`
| Trường / Quy tắc | `min - 1` (Invalid) | `min` (Valid) | `max` (Valid) | `max + 1` (Invalid) | Mã TC đại diện |
|---|---|---|---|---|---|
| Ngày chốt kỳ hóa đơn (`billingAnchorDay`) | `0` hoặc `-1` | `1` | `28` (hoặc `31` chuẩn hóa cuối tháng) | `32` | `UC27_VAL_003`, `UC27_VAL_004` |
| Thời hạn HĐ (`endDate - startDate`) | `≤ 0 ngày` (`endDate ≤ startDate`) | `1 tháng` (hoặc `1 ngày` ngắn hạn) | `60 tháng` | Vượt ngưỡng / ngày rỗng | `UC27_VAL_005..007` |
| Số tiền quyết toán thanh lý (`netSettlement`) | — | `< 0` (khách đóng thêm) | `0` (cân bằng) / `> 0` (Host hoàn cọc) | Sai lệch so với tổng hóa đơn + khấu trừ | `UC31_VAL_002..006` |

---

### 3.5 Phân hệ 5 — Ghi & Kiểm tra chỉ số điện/nước theo kỳ (`UC37`)

#### Bảng Phân hoạch tương đương (EP) & Giá trị biên (BVA) — `UC37`
| Đầu vào / Quy tắc | Lớp hợp lệ / Biên hợp lệ | Lớp không hợp lệ / Biên lỗi | Mã TC đại diện |
|---|---|---|---|
| Phạm vi kỳ & Phòng | Chọn kỳ hợp lệ, tòa nhà & phòng đang có HĐ `ACTIVE` có gán dịch vụ đồng hồ (Điện/Nước) | Kỳ đã khóa sổ (đã phát hành hóa đơn); phòng không có dịch vụ theo chỉ số; Host ngoài phạm vi | `UC37_FUNC_001..006`, `UC37_EXC_001..002`, `UC37_SEC_001` |
| Chỉ số mới (`newReading`) so với chỉ số cũ (`oldReading`) | `newReading == oldReading` (tiêu thụ `= 0`, biên `min`), `newReading == oldReading + 0.01` (số thập phân), `newReading > oldReading` | `newReading < oldReading` (biên `min - 1`, trừ khi bật cờ **thay đồng hồ/reset**), `newReading < 0`, chuỗi không phải số | `UC37_VAL_001..004`, `UC37_ALT_001..005` |
| Cảnh báo bất thường (Spike Warning) | Mức tiêu thụ tăng trong ngưỡng bình thường | Mức tiêu thụ vượt ngưỡng đột biến (ví dụ `> 200%` kỳ trước) → cảnh báo xác nhận trước khi lưu | `UC37_ALT_003`, `UC37_VAL_004` |

---

### 3.6 Phân hệ 6 — Chu kỳ Hóa đơn & Thông báo (`UC48`, `UC49`, `UC50`, `UC61`)

#### Bảng Phân hoạch tương đương (EP) & Giá trị biên (BVA) — `UC48 / UC49 / UC50 / UC61`
| Use Case | Lớp hợp lệ (Valid) & Giá trị biên (BVA) | Lớp không hợp lệ (Invalid) & Ngoại lệ | Mã TC đại diện |
|---|---|---|---|
| **UC48** (Lập hóa đơn nháp) | HĐ `ACTIVE` đủ dữ liệu chỉ số kỳ; tính đúng tiền phòng (gồm prorate ngày lẻ biên `1` ngày đến `31` ngày) + dịch vụ cố định + dịch vụ đồng hồ + phụ phí tạm tính | Chưa chốt chỉ số bắt buộc; đã tồn tại hóa đơn kỳ đó (chống trùng); HĐ chưa hiệu lực hoặc đã thanh lý | `UC48_FUNC_001..006`, `UC48_ALT_001..007`, `UC48_VAL_001..003`, `UC48_EXC_001..003` |
| **UC49** (Điều chỉnh hóa đơn nháp) | Hóa đơn ở trạng thái `DRAFT`; thêm/sửa/xóa dòng phụ phí/giảm trừ (`discount ≤ subtotal`, tổng cuối `≥ 0`); tính lại tổng tiền chính xác | Sửa hóa đơn đã `ISSUED`/`PAID` (bị khóa); giảm trừ vượt tổng tiền khiến `totalAmount < 0`; thiếu lý do điều chỉnh | `UC49_FUNC_001..007`, `UC49_ALT_001..009`, `UC49_EXC_001..003`, `UC49_SEC_001` |
| **UC50** (Phát hành hóa đơn) | Hóa đơn `DRAFT` hợp lệ (`totalAmount ≥ 0`, có ngày đến hạn `dueDate ≥ issueDate`); phát hành đơn lẻ hoặc hàng loạt (batch `1..N`); khóa chỉnh sửa & sinh mã VietQR | Phát hành hóa đơn đã `ISSUED`/`PAID`; `dueDate < issueDate`; tổng tiền âm; lỗi đồng bộ PDF/QR | `UC50_FUNC_001..006`, `UC50_ALT_001..008`, `UC50_EXC_001..005`, `UC50_SEC_001` |
| **UC61** (Gửi thông báo phát hành HĐ) | Gửi email/in-app/push tự động khi phát hành hoặc gửi lại (resend) đơn lẻ/hàng loạt; lưu lịch sử dispatch (`SENT`/`FAILED`) & retry khi lỗi SMTP/Brevo | Khách thuê không có email/kênh nhận hợp lệ; hóa đơn còn ở `DRAFT` (chưa phát hành); nhà cung cấp email timeout → đánh dấu `FAILED` cho phép retry | `UC61_FUNC_001..007`, `UC61_ALT_001..006`, `UC61_EXC_001..005`, `UC61_SEC_001` |

---

### 3.7 Phân hệ 7 — Thanh toán, Duyệt biên lai 1 chạm (`UC46`), Sổ quỹ & Lời/Lỗ (`UC44`, `UC46`, `UC57`, `UC74`)

#### A. Bảng EP & BVA — `UC44`, `UC57`, `UC74`
| Use Case | Lớp hợp lệ (Valid) & Giá trị biên (BVA) | Lớp không hợp lệ (Invalid) & Ngoại lệ | Mã TC đại diện |
|---|---|---|---|
| **UC44** (Ghi nhận thanh toán thủ công) | Hóa đơn `ISSUED`/`PARTIALLY_PAID`; số tiền thu `1 VND` (`min`) đến `remainingBalance` (`max`); phương thức Tiền mặt/Chuyển khoản; tự động ghi sổ quỹ (UC58) | Số tiền `≤ 0` (`min - 1`) hoặc `> remainingBalance` (`max + 1`); hóa đơn đã `PAID` hoặc `DRAFT`; thiếu nguồn quỹ | `UC44_FUNC_001..005`, `UC44_ALT_001..006`, `UC44_VAL_001..004`, `UC44_EXC_001..004` |
| **UC57** (Giao dịch thu/chi thủ công sổ quỹ) | Chọn loại Thu (`IN`) / Chi (`OUT`), danh mục, phạm vi (Tòa nhà/Phòng/Chung), nguồn quỹ hợp lệ, số tiền `≥ 1 VND`, ngày giao dịch hợp lệ | Số tiền `≤ 0`; thiếu danh mục/nguồn quỹ; xóa/sửa giao dịch khóa sổ hoặc giao dịch sinh tự động từ hóa đơn; Host khác truy cập sổ quỹ | `UC57_FUNC_001..005`, `UC57_ALT_001..006`, `UC57_VAL_001..004`, `UC57_EXC_001..003`, `UC57_SEC_001` |
| **UC74** (Phân tích doanh thu, chi phí, lời lỗ) | Bộ lọc kỳ (`fromDate ≤ toDate`, biên 1 ngày / 1 tháng / 1 năm), theo tòa nhà; `Net Profit = Total Revenue - Total Expense` khớp sổ quỹ; xuất báo cáo | `fromDate > toDate`; khoảng kỳ không có giao dịch (trả `0` không crash biểu đồ); Tenant cố gọi API báo cáo của Host (403) | `UC74_FUNC_001..007`, `UC74_ALT_001..009`, `UC74_VAL_001..002`, `UC74_SEC_001` |

#### B. Thiết kế bộ 18 Test Case hộp đen chi tiết mới cho **UC46 — Duyệt biên lai chuyển khoản 1 chạm và gạch nợ hóa đơn**

**Phân tích EP & BVA của UC46:**
- **EP (Số tiền thực nhận vs Dư nợ `remainingBalance`):**
  - `Invalid`: `amount ≤ 0` hoặc không phải số.
  - `Partial (Alt 3a)`: `0 < amount < remainingBalance` → Hóa đơn sang `PARTIALLY_PAID`, giữ nguyên dư nợ `> 0`.
  - `Exact (Main)`: `amount == remainingBalance` → Hóa đơn sang `PAID`, dư nợ `= 0`.
  - `Overpayment (Alt 3b)`: `amount > remainingBalance` → Cảnh báo tiền thừa, yêu cầu chọn phương án xử lý (*Hoàn ngoài hệ thống* / *Cấn trừ kỳ sau*), ghi sổ quỹ đúng bằng `remainingBalance`, lưu vết ghi chú tiền thừa.
- **BVA (Số tiền & Batch):**
  - Tiền: `0` (`min-1`), `1 VND` (`min`), `remainingBalance - 1` (biên trên Partial), `remainingBalance` (khớp 100%), `remainingBalance + 1` (biên dưới Overpayment).
  - Batch 1-Tap (Alt 2a): `0` mục chọn (nút bị disable), `1` mục, `N` mục (chỉ duyệt nhóm có huy hiệu xanh "Khớp 100%").

**Danh sách 18 Test Case hộp đen chuẩn hóa cho UC46:**

| TC ID | Kỹ thuật & Loại | Luồng đặc tả | Kịch bản & Dữ liệu kiểm thử (EP / BVA / State) | Kết quả mong đợi |
|---|---|---|---|---|
| `UC46_FUNC_001` | `EP · Happy` | Luồng chính (B1–B10) | Host bấm 1 chạm **"Xác nhận đã nhận tiền"** cho biên lai `PENDING_HOST_REVIEW` khớp 100% (`amount == remainingBalance`) | Biên lai → `APPROVED` (ghi người duyệt + timestamp); tạo Payment + CashLedger `IN` nguyên tử; Invoice → `PAID` (dư nợ `= 0`); gửi biên lai điện tử cho khách |
| `UC46_FUNC_002` | `EP · Happy` | Luồng chính (B2) | Host mở thẻ đối chiếu từ thông báo đẩy hoặc danh sách "Biên lai chờ duyệt" | Hiển thị đầy đủ: phòng/khách, dư nợ HĐ, số tiền & nội dung OCR, huy hiệu xanh "Khớp 100%", ảnh gốc hỗ trợ zoom, 2 nút Xác nhận/Từ chối |
| `UC46_FUNC_003` | `STATE · Happy` | Luồng chính (B6–B8) | Hóa đơn đang `PARTIALLY_PAID` (dư nợ `1,500,000`), khách gửi biên lai đúng `1,500,000` và Host duyệt | Cộng dồn `paidAmount`, đưa dư nợ về `0`, Invoice chuyển `PARTIALLY_PAID → PAID`, sổ quỹ ghi nhận đúng `1,500,000` |
| `UC46_ALT_001` | `EP · Happy` | Alt `2a` (Batch 1-Tap) | Host chọn `3` biên lai đều có huy hiệu xanh "Khớp 100%" và bấm **"Duyệt tất cả mục đã chọn"** | Xử lý tuần tự B4–B9 cho cả 3 biên lai, cả 3 hóa đơn sang `PAID`, danh sách chờ duyệt tự làm mới |
| `UC46_ALT_002` | `EP · Happy` | Alt `3a` (Partial Payment) | Dư nợ `3,000,000`; Host bấm **"Sửa số tiền thực nhận"** nhập `2,000,000` → **"Xác nhận thanh toán một phần"** | Ghi Payment & sổ quỹ `2,000,000`; dư nợ còn `1,000,000`; Invoice → `PARTIALLY_PAID`; biên lai → `APPROVED` |
| `UC46_ALT_003` | `EP · Happy` | Alt `3b` (Overpayment) | Dư nợ `3,000,000`, biên lai `3,200,000`; Host chọn phương án **"Ghi nhận cấn trừ kỳ sau"** (hoặc hoàn ngoài) → **"Xác nhận tất toán hóa đơn"** | Cảnh báo tiền thừa `200,000`; ghi Payment & sổ quỹ đúng `3,000,000`; Invoice → `PAID`; lưu vết ghi chú xử lý `200,000` |
| `UC46_ALT_004` | `STATE · Happy` | Alt `3c` (Reject) | Host bấm **"Từ chối"**, chọn lý do có sẵn (*"Chưa nhận được tiền trong tài khoản"*) hoặc nhập lý do khác → **"Xác nhận từ chối"** | Biên lai → `REJECTED`; Invoice giữ/trở về `ISSUED` (Chờ thanh toán); gửi thông báo kèm lý do cho khách tải lại |
| `UC46_VAL_001` | `BVA · Negative` | Alt `3a` (Biên `min - 1`) | Host sửa số tiền thực nhận thành `0` VND hoặc `-10,000` VND | Chặn xác nhận (HTTP `400` / lỗi validation UI), không tạo Payment hay sổ quỹ |
| `UC46_VAL_002` | `BVA · Boundary` | Alt `3a` (Biên `min`) | Host sửa số tiền thực nhận thành `1` VND (biên dưới hợp lệ) cho HĐ dư nợ `3,000,000` | Chấp nhận thanh toán một phần `1` VND, dư nợ còn `2,999,999`, Invoice → `PARTIALLY_PAID` |
| `UC46_VAL_003` | `BVA · Boundary` | Alt `3a` (Biên trên Partial) | Host nhập `remainingBalance - 1` (`2,999,999` cho HĐ `3,000,000`) | Invoice vẫn ở `PARTIALLY_PAID` với dư nợ `1` VND (không được đánh dấu `PAID`) |
| `UC46_VAL_004` | `BVA · Boundary` | Alt `3b` (Biên dưới Overpay) | Biên lai có số tiền `remainingBalance + 1` (`3,000,001` cho HĐ `3,000,000`) | Hệ thống bật cảnh báo tiền thừa `1` VND và bắt buộc chọn phương án xử lý trước khi tất toán |
| `UC46_VAL_005` | `BVA · Negative` | Alt `2a` & `3c` | (a) Không chọn mục nào (`0` item) khi bấm duyệt hàng loạt; (b) Từ chối nhưng để trống lý do | (a) Nút "Duyệt tất cả" bị vô hiệu hóa; (b) Chặn từ chối, yêu cầu chọn/nhập lý do hợp lệ |
| `UC46_EXC_001` | `STATE · Negative` | Exc `5a` (Đã xử lý trước) | Biên lai đã chuyển sang `APPROVED` hoặc `REJECTED` trước đó; Host gửi lại yêu cầu duyệt | Hủy ghi nhận trùng, báo *"Biên lai này đã được xử lý trước đó"*, làm mới danh sách |
| `UC46_EXC_002` | `STATE · Negative` | Exc `5b` (HĐ đã tất toán) | Hóa đơn đã được gạch nợ bằng tiền mặt (UC44) về dư nợ `= 0` trong lúc biên lai đang chờ duyệt | Chặn gạch nợ đè, báo *"Hóa đơn này đã được tất toán trước đó. Vui lòng kiểm tra lại để tránh thu trùng tiền của khách"* |
| `UC46_EXC_003` | `STATE · Negative` | Exc `8a` (Lỗi DB / Rollback) | Giả lập lỗi DB khi ghi sổ quỹ ở bước 7 trong giao dịch nguyên tử | Toàn bộ transaction bị rollback (không có Payment, không có CashLedger, Invoice không đổi), biên lai giữ nguyên `PENDING_HOST_REVIEW`, báo lỗi hệ thống |
| `UC46_CONC_001` | `STATE · Negative` | Exc `5a` (Đồng thời 2 tab) | 2 phiên Host cùng bấm "Xác nhận đã nhận tiền" trên cùng 1 biên lai/hóa đơn tại thời điểm `t` | Nhờ khóa bản ghi hóa đơn (pessimistic/optimistic lock): đúng 1 phiên thành công, phiên còn lại nhận lỗi xung đột, không nhân đôi sổ quỹ |
| `UC46_SEC_001` | `EP · Negative` | Tiền điều kiện RBAC | Host B (không quản lý tòa nhà) hoặc Tenant gọi API duyệt/từ chối biên lai của Host A | Hệ thống từ chối `403 Forbidden`, không thay đổi trạng thái biên lai/hóa đơn |
| `UC46_UX_001` | `EP · Happy` | B2 (Hiển thị đối chiếu) | Kiểm tra phóng to ảnh biên lai, đối chiếu màu nhãn khớp (xanh 100% vs vàng lệch số tiền) trên desktop & mobile | Ảnh zoom sắc nét không vỡ layout, nhãn khớp trực quan rõ ràng, nút thao tác không bấm trùng khi đang loading |

---

## 4. Kiểm thử Chuyển trạng thái (State Transition Testing)

### 4.1 Sơ đồ trạng thái 5 thực thể cốt lõi

#### 1. Phòng (`Room` — liên thông UC13, UC16, UC24, UC25, UC27, UC31)
```mermaid
stateDiagram-v2
    [*] --> VACANT : UC13 Tạo phòng mới
    VACANT --> RESERVED : UC24 Lập HĐ đặt cọc (UC16)
    RESERVED --> VACANT : UC25 Hủy đặt cọc / Hết hạn cọc
    RESERVED --> OCCUPIED : UC27 Chuyển đổi cọc thành HĐ thuê
    VACANT --> OCCUPIED : UC27 Lập HĐ thuê trực tiếp
    OCCUPIED --> VACANT : UC31 Thanh lý HĐ thuê
    VACANT --> MAINTENANCE : Đưa vào bảo trì
    MAINTENANCE --> VACANT : Hoàn tất bảo trì
```

#### 2. Hợp đồng đặt cọc (`DepositContract` — UC24, UC25)
```mermaid
stateDiagram-v2
    [*] --> DRAFT : Lưu nháp HĐ đặt cọc
    [*] --> RESERVED : Tạo & xác nhận đặt cọc
    DRAFT --> RESERVED : Xác nhận cọc
    DRAFT --> CANCELLED : UC25 Hủy cọc nháp
    RESERVED --> CONVERTED : UC27 Chuyển thành HĐ thuê
    RESERVED --> CANCELLED : UC25 Hủy cọc (Hoàn/Tịch thu UC59)
    RESERVED --> EXPIRED : Quá hạn nhận phòng
    CONVERTED --> [*]
    CANCELLED --> [*]
```

#### 3. Hợp đồng thuê (`RentalContract` — UC27, UC31)
```mermaid
stateDiagram-v2
    [*] --> DRAFT : Tạo nháp HĐ thuê
    [*] --> ACTIVE : Ký & kích hoạt HĐ thuê
    DRAFT --> ACTIVE : Kích hoạt HĐ
    ACTIVE --> TERMINATED : UC31 Thanh lý & quyết toán
    TERMINATED --> [*]
```

#### 4. Hóa đơn (`Invoice` — UC48, UC49, UC50, UC44, UC46)
```mermaid
stateDiagram-v2
    [*] --> DRAFT : UC48 Lập hóa đơn nháp
    DRAFT --> DRAFT : UC49 Điều chỉnh khoản mục
    DRAFT --> ISSUED : UC50 Phát hành hóa đơn (+UC61)
    ISSUED --> PARTIALLY_PAID : UC44 / UC46 Thanh toán một phần
    PARTIALLY_PAID --> PARTIALLY_PAID : Thu thêm chưa đủ dư nợ
    PARTIALLY_PAID --> PAID : UC44 / UC46 Tất toán phần dư nợ còn lại
    ISSUED --> PAID : UC44 / UC46 Thanh toán đủ / Overpayment
    PAID --> [*]
```

#### 5. Biên lai chuyển khoản (`PaymentProof` — UC46)
```mermaid
stateDiagram-v2
    [*] --> PENDING_HOST_REVIEW : Khách tải biên lai (UC45)
    PENDING_HOST_REVIEW --> APPROVED : UC46 Duyệt 1 chạm / Batch / Partial / Overpay
    PENDING_HOST_REVIEW --> REJECTED : UC46 Từ chối kèm lý do (Alt 3c)
    PENDING_HOST_REVIEW --> PENDING_HOST_REVIEW : Lỗi DB Rollback (Exc 8a)
    APPROVED --> [*]
    REJECTED --> [*]
```

### 4.2 Ma trận chuyển trạng thái bất hợp lệ (Negative State Transitions)
| Thực thể | Trạng thái hiện tại | Hành động cấm (Invalid Event) | Kết quả hệ thống bắt buộc | Mã TC truy vết |
|---|---|---|---|---|
| `Room` | `OCCUPIED` / `RESERVED` | Lập HĐ đặt cọc mới (UC24) hoặc HĐ thuê mới (UC27) | Chặn thao tác, giữ nguyên trạng thái phòng | `UC24_EXC_001`, `UC27_EXC_001` |
| `DepositContract` | `CONVERTED` / `CANCELLED` | Hủy đặt cọc lại (UC25) hoặc sửa thông tin cọc (UC24) | Từ chối `409 Conflict` / `400`, không hoàn tiền trùng | `UC24_EXC_005`, `UC25_EXC_001..003` |
| `RentalContract` | `TERMINATED` | Thanh lý lại (UC31) hoặc lập hóa đơn kỳ mới (UC48) | Chặn thao tác, không phát sinh công nợ mới | `UC31_EXC_001`, `UC48_EXC_002` |
| `Invoice` | `ISSUED` / `PAID` | Sửa dòng chi tiết nháp (UC49) hoặc phát hành lại (UC50) | Chặn chỉnh sửa (`409`), bảo toàn bất biến kế toán | `UC49_EXC_001`, `UC50_EXC_001` |
| `Invoice` | `PAID` (dư nợ `= 0`) | Ghi nhận thanh toán thủ công (UC44) hoặc duyệt biên lai (UC46 Exc `5b`) | Chặn gạch nợ đè, cảnh báo chống thu trùng tiền | `UC44_EXC_001`, `UC46_EXC_002` |
| `PaymentProof` | `APPROVED` / `REJECTED` | Host duyệt hoặc từ chối lại từ tab/thiết bị khác (UC46 Exc `5a`) | Hủy thao tác trùng, không ghi nhân đôi sổ quỹ | `UC46_EXC_001`, `UC46_CONC_001` |

---

## 5. Phân tích lỗ hổng (Gap Analysis) làm đầu vào cho T4 & T5

Từ kết quả đối soát baseline (T1) và dữ liệu thực thi Excel (T3.1), có **3 nhóm lỗ hổng ưu tiên xử lý ngay ở T4–T5**:

1. **4 Test Case hộp đen đang ghi nhận `Fail` trong Excel cần kiểm chứng & fix/re-test:**
   - `UC13_FUNC_001`: Thêm phòng mới thành công trên tầng đã tồn tại *(đã có Bug Report `BugReport_UC13_FUNC_001.docx`)*.
   - `UC13_EXC_006`: Tòa nhà bị xóa hoặc ngừng khả dụng trước khi Host xác nhận lưu phòng/tầng *(đã có test BE `RoomAndFloorInactiveBuildingTest.java`, cần đồng bộ re-test UI)*.
   - `UC13_EXC_012`: Thêm tầng mới bỏ trống tên tầng / cấp tầng không nguyên / trùng cấp tầng.
   - `UC37_FUNC_001`: Tra cứu và chọn kỳ tính tiền theo phạm vi ngày, tòa nhà và phòng trên màn hình Ghi chỉ số.
2. **2 Test Frontend đang `Fail` (xử lý ở T5):**
   - `tests/cancelDepositModal.test.tsx` (liên quan trực tiếp `UC25` hủy đặt cọc + hoàn cọc UC59).
   - `tests/depositContractRouting.test.tsx` (liên quan trực tiếp `UC24` đóng modal tạo hợp đồng đặt cọc).
3. **Trạng thái Backend (T4 — Đã hoàn tất 2026-12-18):**
   - `ProvisionalChargeServiceIntegrationTest.java` (`UC48`/`UC49`) đã được khôi phục thành công (**40/40 pass**).
   - Toàn bộ **1,535/1,535 BE tests pass** và cả 7 nhóm package cốt lõi đều vượt ngưỡng **≥ 70%** JaCoCo (`service` 74.87%, `meter` 92.07%, `provisional` 95.41%, `usage` 82.51%, `notification` 85.16%, `security` 94.92%, `validation` 96.23%). Các test mới tiếp theo (T5 FE) áp dụng đúng quy ước gắn mã `TC ID` tại Mục 1.2.
