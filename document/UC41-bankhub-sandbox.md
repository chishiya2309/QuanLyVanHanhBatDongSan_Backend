# Thiết lập SePay Bank Hub Sandbox cho UC41

Dùng hai tài khoản Host thử nghiệm, cơ sở dữ liệu PostgreSQL riêng và tài khoản ngân hàng mẫu do SePay công bố. Các bước dưới đây cấu hình một merchant Sandbox. Host thao tác trên màn hình **Quản lý nguồn tiền** và không cần nhập khóa hoặc URL webhook.

## 1. Chuẩn bị thông tin xác thực

- Lấy **Sandbox Client ID** và **Sandbox Client Secret** của cùng merchant từ SePay. Trang Sandbox hướng dẫn dùng mục **Liên hệ ngay** để được cấp bộ riêng. Thông tin ví dụ trên trang là placeholder. SePay CLI có thể tự cấp credential cho ngữ cảnh CLI và không in các khóa đó. Backend cần bộ Sandbox được cấp cho backend. [Thông tin Sandbox](https://developer.sepay.vn/vi/bankhub/thong-tin-sandbox) · [SePay CLI Bank Hub](https://developer.sepay.vn/vi/agents/cli/bankhub)
- Dùng hai khóa khác nhau cho callback. **Webhook vòng đời** dùng khóa cấu hình merchant gửi qua `X-Secret-Key`. **IPN** dùng khóa merchant gửi qua `Authorization: Apikey …`. Dùng khóa IPN đã được cấp hoặc đặt qua công cụ Sandbox được phép cho merchant tương ứng. **ngrok authtoken** lấy từ tài khoản ngrok và chỉ cấu hình cho ngrok agent. [Webhook merchant](https://developer.sepay.vn/vi/bankhub/api/api-webhook/cap-nhat-webhook) · [Xác thực IPN](https://developer.sepay.vn/vi/bankhub/thong-bao-bien-dong-so-du) · [ngrok cho Windows](https://ngrok.com/download/windows)

## 2. Tạo hai Company XID

Mỗi Company thuộc một merchant Bank Hub và có thể sở hữu nhiều tài khoản ngân hàng. RentOps gán một Company riêng cho mỗi Host thử nghiệm. Dùng cùng base URL `https://bankhub-api-sandbox.sepay.vn` cho các yêu cầu bên dưới. [API tạo công ty](https://developer.sepay.vn/vi/bankhub/api/cong-ty/tao-cong-ty) · [API chi tiết tài khoản](https://developer.sepay.vn/vi/bankhub/api/tai-khoan-ngan-hang/chi-tiet-tai-khoan)

1. Trong công cụ HTTP cục bộ, gọi `POST /v1/token` với Basic Auth, username là Sandbox Client ID, password là Sandbox Client Secret và body rỗng. Giữ `access_token` trong phiên làm việc cục bộ.
2. Gọi `POST /v1/company/create` với Bearer token hai lần. Body lần lượt là `{"full_name":"RentOps UC41 Host A","status":"Active"}` và `{"full_name":"RentOps UC41 Host B","status":"Active"}`. Dùng tên khác nếu merchant đã có tên đó. Ghi lại hai giá trị `data.xid`. Nếu công ty đã được chuẩn bị từ trước, dùng XID đã có.
3. Gọi `GET /v1/company/{xid}` cho từng XID bằng cùng Bearer token. Kiểm tra `data.status=Active`, `data.active=1` và `data.configuration.transaction_amount` lớn hơn 0 hoặc `Unlimited`. Nếu cần chỉnh hạn mức, thực hiện trên đúng merchant Sandbox theo công cụ SePay được cấp. [Lấy token](https://developer.sepay.vn/vi/bankhub/api/tao-token) · [Chi tiết công ty](https://developer.sepay.vn/vi/bankhub/api/cong-ty/chi-tiet-cong-ty) · [Điều kiện gửi IPN](https://developer.sepay.vn/vi/bankhub/thong-bao-bien-dong-so-du)

## 3. Nạp cấu hình và ánh xạ vào PostgreSQL local

Từ thư mục backend, sao chép mẫu ra ngoài repo. Điền thông tin cục bộ vào bản sao. Đặt `enabled=true` khi cấu hình đã đầy đủ.

```powershell
$bankHubDir = Join-Path $env:LOCALAPPDATA 'RentOps'
New-Item -ItemType Directory -Force -Path $bankHubDir | Out-Null
$bankHubConfig = Join-Path $bankHubDir 'bankhub-local.properties'
if (-not (Test-Path $bankHubConfig)) {
    Copy-Item .\docs\uc41-bankhub-local.properties.example $bankHubConfig
}
```

Sau khi điền bản sao cấu hình, chạy backend trong cùng cửa sổ PowerShell.

```powershell
$env:SPRING_CONFIG_ADDITIONAL_LOCATION = ([uri]$bankHubConfig).AbsoluteUri
$env:SPRING_PROFILES_ACTIVE = 'dev,local'
.\mvnw.cmd spring-boot:run
```

Profile `local` trong `src/main/resources/application-local.yaml` dùng PostgreSQL local và Flyway. Nếu chưa có DB local theo file đó, chuẩn bị DB theo README backend hoặc cấu hình datasource riêng trong bản sao ngoài repo. Giữ thứ tự profile `dev,local` và kiểm tra DB đích trước khi chạy migration. Cấu hình frontend hiện có dùng Vite để truy cập backend local. Đặt `completion-url` thành đường dẫn `/funding-sources` của frontend đang dùng. Bản mẫu dùng loopback cho Sandbox local. Nếu SePay không chấp nhận URL loopback, dùng địa chỉ HTTPS của frontend thử nghiệm.

Với URL hoàn tất trong mẫu, chạy `npm run dev -- --port 3000 --strictPort` từ thư mục frontend và mở `http://localhost:3000`.

| Biến môi trường backend | Giá trị |
| --- | --- |
| `APP_UC41_BANKHUB_ENABLED` | `true` sau khi đã nạp đủ cấu hình |
| `APP_UC41_MOCK_ENABLED` | `false` |
| `APP_UC41_BANKHUB_CLIENT_ID`, `APP_UC41_BANKHUB_CLIENT_SECRET` | Hai giá trị backend do SePay cấp |
| `APP_UC41_BANKHUB_WEBHOOK_KEY`, `APP_UC41_BANKHUB_IPN_KEY` | Hai khóa callback khác nhau |
| `APP_UC41_BANKHUB_HOSTED_HOST` | Chỉ hostname của `hosted_link_url` Sandbox do SePay xác nhận |
| `APP_UC41_BANKHUB_COMPLETION_URL` | URL cố định của màn hình nguồn tiền |
| `APP_UC41_BANKHUB_SUPPORTED_ACCOUNTS` | Danh sách `BANK_CODE:account_type` phân tách bằng dấu phẩy, đối chiếu mã ngân hàng nội bộ và mẫu Sandbox |
| `APP_UC41_BANKHUB_BANK_CODE_MAP` | Tùy chọn, danh sách `BANK_HUB_CODE:LOCAL_BANK_CODE` đã đối chiếu thực tế |
| `APP_UC41_BANKHUB_LINK_TIME_ZONE` | IANA zone đã xác nhận cho `expires_at` không có offset |
| `APP_UC41_BANKHUB_TRANSACTION_TIME_ZONE` | Có thể để trống. Thời gian không có offset khi đó vào kiểm tra thủ công |

Để xác nhận hostname và cách diễn giải `expires_at` trước khi bật backend, dùng API tạo một Link Token thử bằng Company Sandbox. Đọc hostname của `hosted_link_url` và hỏi SePay xác nhận múi giờ nếu `expires_at` không có offset. Thu hồi Link Token thử sau khi kiểm tra. [Tạo Link Token](https://developer.sepay.vn/vi/bankhub/api/link-token/tao-link-token) · [Thu hồi Link Token](https://developer.sepay.vn/vi/bankhub/api/link-token/thu-hoi-link-token)

Chỉ đưa vào danh sách hỗ trợ những tổ hợp đã chọn để thử trên Sandbox. SePay có ngân hàng chỉ đồng bộ tiền vào qua VA và có yêu cầu riêng với nội dung chuyển khoản của VietinBank. Các luồng VietQR và xác nhận thủ công hiện có vẫn dùng được. Dùng ACB hoặc MBBank theo danh sách tài khoản mẫu để thử luồng liên kết thông thường. Dùng tài khoản mẫu OCB hoặc KienLongBank nếu cần kiểm chứng hủy kiểu vô hiệu hóa và khôi phục. [Giới hạn theo ngân hàng](https://developer.sepay.vn/vi/bankhub/tong-quan) · [Tài khoản mẫu Sandbox](https://developer.sepay.vn/vi/bankhub/thong-tin-sandbox)

Sau khi Flyway chạy V29, mở DB Sandbox local. Xác định đúng `hosts.id` của hai Host thử nghiệm. Dùng ID của bảng `hosts`, vì UC41 xác định phạm vi theo Host.

```sql
SELECT id, business_name FROM hosts ORDER BY business_name;

BEGIN;
INSERT INTO bankhub_companies (host_id, mode, company_xid)
VALUES
    ('<HOST_A_UUID>', 'SANDBOX', '<COMPANY_A_XID>'),
    ('<HOST_B_UUID>', 'SANDBOX', '<COMPANY_B_XID>');
COMMIT;

SELECT host_id, mode, company_xid
FROM bankhub_companies
WHERE mode = 'SANDBOX';
```

## 4. Mở tunnel ngrok và đăng ký callback

Đăng nhập hoặc cấu hình ngrok agent theo hướng dẫn chính thức. Mở tunnel tới port backend local. Traffic Policy trong repo chỉ chuyển tiếp hai route POST dưới đây. Tắt HTTP inspection cho tunnel này để tránh lưu header khóa trong trình xem lưu lượng cục bộ. [ngrok CLI](https://ngrok.com/docs/gateway/agent/cli) · [Traffic Policy](https://ngrok.com/docs/gateway/traffic-policy/getting-started/agent-endpoints)

```powershell
ngrok http 8080 --inspect=false --traffic-policy-file .\docs\uc41-bankhub-ngrok.yml
```

Gán domain HTTPS mà ngrok báo cho hai URL của merchant Sandbox.

- **Lifecycle webhook:** `https://<NGROK_DOMAIN>/api/v1/uc41/bankhub/sandbox/webhook`. Đọc `GET /v1/webhook` trước. Nếu webhook hiện tại thuộc một môi trường hoặc ứng dụng khác, dùng merchant Sandbox dành riêng hoặc xử lý việc chuyển cấu hình với quản trị viên merchant trước. Đăng ký bằng `POST /v1/webhook`, với `webhook_url`, `auth_type=SECRET_KEY`, `secret_key`, `active=1` và danh sách sự kiện. Bắt buộc có `BANK_ACCOUNT_LINKED`, `BANK_ACCOUNT_REACTIVATED`, `BANK_ACCOUNT_UNLINKED`, `BANK_ACCOUNT_INACTIVATED`. Các sự kiện hết hạn, lỗi và bỏ dở có thể được thêm theo danh sách merchant hỗ trợ. Đọc lại cấu hình sau khi đăng ký. [Đọc webhook](https://developer.sepay.vn/vi/bankhub/api/api-webhook/thong-tin-webhook) · [Đăng ký webhook](https://developer.sepay.vn/vi/bankhub/api/api-webhook/cap-nhat-webhook) · [Danh mục sự kiện](https://developer.sepay.vn/vi/bankhub/webhook-event)
- **IPN:** `https://<NGROK_DOMAIN>/api/v1/uc41/bankhub/sandbox/ipn`. Đăng ký qua kênh merchant được SePay hỗ trợ. Nếu CLI đang quản lý chính merchant chứa hai Company XID ở trên, chạy `sepay bankhub ipn get`, sau đó `sepay bankhub ipn set https://<NGROK_DOMAIN>/api/v1/uc41/bankhub/sandbox/ipn` và nhập khóa bằng chế độ nhập ẩn khi được hỏi. Đọc lại bằng `ipn get`. Nếu CLI và credential backend trỏ đến hai merchant khác nhau, dùng kênh cấu hình IPN do SePay cung cấp cho merchant backend. [Hướng dẫn IPN](https://developer.sepay.vn/vi/bankhub/thong-bao-bien-dong-so-du) · [SePay CLI Bank Hub](https://developer.sepay.vn/vi/agents/cli/bankhub)

## 5. Kiểm tra trước nghiệm thu

1. Xác nhận Flyway đã áp dụng V29 và hai Host có hai Company XID riêng. Dùng credential backend gọi thành công API công ty cho cả hai.
2. Gửi POST JSON rỗng, không kèm khóa, vào hai URL ngrok. Cả hai phải trả `401`. Thử một đường dẫn khác qua tunnel để kiểm tra Traffic Policy trả `404`.
3. Đăng nhập frontend bằng từng Host thử nghiệm. Mở **Quản lý nguồn tiền → Xác nhận thanh toán tự động**. Xem nhãn **Sandbox**. Chọn ngân hàng và loại tài khoản có trong cấu hình, kiểm tra khả năng thiết lập. Tổ hợp không hỗ trợ vẫn hiện hướng dẫn chuyển khoản, VietQR và xác nhận thủ công.
4. Kiểm tra lại URL và trạng thái webhook/IPN của merchant. Giữ backend, frontend và ngrok đang chạy khi nghiệm thu. Báo Codex đã cấu hình xong bằng tên môi trường hoặc đường dẫn file cục bộ, không dán secret. Lúc đó mới thực hiện bài kiểm thử Hosted Link, hủy và khôi phục, rồi tạo giao dịch mẫu để xác nhận callback SePay thực sự đến. [Mẫu tài khoản Sandbox](https://developer.sepay.vn/vi/bankhub/thong-tin-sandbox) · [API giả lập giao dịch](https://developer.sepay.vn/vi/bankhub/api/api-giao-dich/gia-lap-giao-dich)

```powershell
$bankHubPublic = 'https://<NGROK_DOMAIN>'
curl.exe -i -X POST "$bankHubPublic/api/v1/uc41/bankhub/sandbox/webhook" -H "Content-Type: application/json" --data "{}"
curl.exe -i -X POST "$bankHubPublic/api/v1/uc41/bankhub/sandbox/ipn" -H "Content-Type: application/json" --data "{}"
curl.exe -i "$bankHubPublic/actuator/health"
```
