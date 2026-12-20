# Kiểm thử Hiệu năng API bằng Grafana k6 (Tầng 5 — RentOps Backend)

Bộ kịch bản k6 kiểm chứng hiệu năng và độ ổn định chịu tải cho **5 nhóm API cốt lõi** của RentOps Backend theo chuẩn Rubric **TC2.5 — Kiểm thử phần mềm**.

## 1. Phạm vi API & Ngưỡng SLO (Thresholds)

| Nhóm API | Endpoints kiểm thử |
|---|---|
| **Auth & Session (UC02)** | `GET /api/v1/auth/csrf`, `POST /api/v1/auth/login`, `GET /api/v1/auth/me` |
| **Phòng, Tòa nhà & Tài sản (UC13/17)** | `GET /api/v1/buildings`, `GET /api/v1/rooms/search`, `GET /api/v1/assets` |
| **Hợp đồng (UC24/27)** | `GET /api/v1/deposit-contracts`, `GET /api/v1/rental-contracts`, `GET /api/v1/rental-contracts/expiring-count` |
| **Hóa đơn (UC48–50)** | `GET /api/v1/invoices/host` |
| **Báo cáo & Sổ quỹ (UC57/74)** | `GET /api/v1/dashboard/summary`, `GET /api/v1/cash-ledger`, `GET /api/v1/reports/finance`, `GET /api/v1/reports/profit-loss` |

**Ngưỡng bắt buộc (CI / Defense Gate):**
- `http_req_failed < 1%` (`rate<0.01`)
- `http_req_duration p(95) < 500ms` và `p(99) < 1000ms`
- `checks > 99%`

## 2. Cấu hình biến môi trường

Không lưu mật khẩu trong mã nguồn. Truyền thông tin đăng nhập tài khoản Host test qua biến môi trường:

| Biến | Mặc định | Mô tả |
|---|---|---|
| `K6_BASE_URL` | `http://localhost:8080` | URL gốc của Backend API (local hoặc staging) |
| `K6_LOGIN_NAME` | *(bắt buộc)* | Email hoặc SĐT tài khoản Host dùng để kiểm thử |
| `K6_PASSWORD` | *(bắt buộc)* | Mật khẩu tài khoản Host test |

## 3. Lệnh chạy

### Windows PowerShell
```powershell
$env:K6_BASE_URL = "http://localhost:8080"
$env:K6_LOGIN_NAME = "<host-email-or-phone>"
$env:K6_PASSWORD = "<host-password>"

# 1. Smoke test (1 VU, 3 vòng lặp qua 12 endpoint lõi)
k6 run tests/performance/smoke-test.js

# 2. Load test (0 -> 10 -> 20 -> 0 VUs trong 75 giây)
k6 run tests/performance/load-test.js
```

### Linux / Jenkins CI
```bash
K6_BASE_URL="http://localhost:8080" \
K6_LOGIN_NAME="$PERF_HOST_USER" \
K6_PASSWORD="$PERF_HOST_PASSWORD" \
k6 run tests/performance/smoke-test.js

K6_BASE_URL="http://localhost:8080" \
K6_LOGIN_NAME="$PERF_HOST_USER" \
K6_PASSWORD="$PERF_HOST_PASSWORD" \
k6 run tests/performance/load-test.js
```

## 4. Báo cáo tự động sinh ra
Sau mỗi lượt chạy, `handleSummary()` tự động lưu kết quả vào `tests/performance/reports/`:
- `smoke-summary.json` & `smoke-summary.md`
- `load-summary.json` & `load-summary.md`
