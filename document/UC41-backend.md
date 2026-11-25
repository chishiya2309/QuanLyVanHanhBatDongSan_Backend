# UC41 — Thiết lập xác nhận thanh toán tự động

Môi trường phát triển tích hợp SePay theo [hướng dẫn Bank Hub Sandbox](UC41-bankhub-sandbox.md). Các bước Mock bên dưới phục vụ kiểm thử nội bộ.

Tài liệu này cập nhật đặc tả UC41 đã được duyệt. Các quy tắc tạm dừng và bật lại dưới đây thay thế việc xét thời điểm phát hành yêu cầu thanh toán trong luồng 3e và 3f.

## Quy tắc đối soát của luồng 3e và 3f

- Xác định điều kiện đối soát theo thời điểm giao dịch do nguồn đáng tin cậy cung cấp và trạng thái kết nối tại thời điểm đó. Khoảng hiệu lực bao gồm mốc bắt đầu và kết thúc ngay trước mốc đóng.
- Giao dịch phát sinh khi kết nối có hiệu lực vẫn có thể đủ điều kiện dù tiếp nhận sau lúc tạm dừng. Giao dịch ở đúng mốc tạm dừng hoặc trong khoảng tạm dừng cần kiểm tra thủ công. Giao dịch thiếu thời điểm đáng tin cậy cũng cần kiểm tra thủ công.
- Bật lại sau khi kiểm tra nguồn tiền và kết nối thành công. Mốc bật lại mở một khoảng hiệu lực mới. Giao dịch đã xử lý thủ công được bỏ qua. Khi chưa biết giao dịch đã được xử lý hay chưa, nghiệp vụ đối soát phải kiểm tra trước khi ghi nhận.
- Kết quả UC41 chỉ mô tả điều kiện để chuyển sang đối soát. Việc phân bổ và ghi nhận thanh toán thuộc nghiệp vụ đối soát.

## API Host

Đường dẫn gốc là `/api/v1/funding-sources/{sourceId}/automatic-payment`. Dùng cookie Host và CSRF theo quy ước quản lý nguồn tiền cho yêu cầu ghi.

| Phương thức và đường dẫn tương đối | Hành vi |
| --- | --- |
| `GET` | Xem `provider`, `mode`, `eligibility`, trạng thái kỹ thuật, lựa chọn bật/tạm dừng, phiên hiện hành, mốc kết nối/kiểm tra, lý do và thao tác khả dụng. |
| `POST /sessions` | Bắt đầu thiết lập hoặc khắc phục với `{"confirmed":true}`. Trả 201, phiên và hướng dẫn hoàn tất phù hợp với provider. |
| `POST /sessions/{sessionId}/cancel` | Hủy phiên. Kết quả phản ánh trường hợp việc dọn dẹp còn chờ. |
| `POST /check` | Kiểm tra kỹ thuật. Giữ lựa chọn tạm dừng của Host. |
| `POST /pause` | Tạm dừng với `{"confirmed":true}`. |
| `POST /resume` | Kiểm tra và bật lại. |
| `POST /unlink` | Ngừng sử dụng liên kết với `{"confirmed":true}`. Trả 202 khi chờ thu hồi. Gọi lại cùng thao tác để thử thu hồi. |

`pendingReconciliationCount` là null khi chưa có nguồn dữ liệu nghiệp vụ cung cấp số lượng chờ đối soát. Chọn thiết lập sau chỉ cần rời màn hình, hoặc gọi hủy nếu đã tạo phiên. Chuyển khoản, VietQR và xác nhận thủ công tiếp tục qua các luồng hiện có.

## Chạy Mock Provider

Chỉ dùng profile `local` hoặc `test` và bật rõ ràng `APP_UC41_MOCK_ENABLED=true`. Đặt `APP_UC41_MOCK_SUPPORTED_BANKS` thành danh sách mã ngân hàng phân cách bằng dấu phẩy và đặt `APP_UC41_MOCK_WEBHOOK_KEY` thành khóa kiểm thử. Tùy chọn `APP_UC41_MOCK_ACCOUNT_TYPE` giới hạn loại tài khoản. UC40 hiện chưa lưu loại tài khoản, nên cấu hình có giới hạn này trả `UNKNOWN`. Khi bỏ giới hạn, danh sách Mock áp dụng cho mọi loại tài khoản. Cấu hình `APP_UC41_MOCK_AVAILABLE` và `APP_UC41_MOCK_REVOCATION_AVAILABLE` có thể dùng để kiểm tra lỗi dịch vụ và lỗi thu hồi.

- Gửi POST vào `callbackPath` từ bước tạo phiên với `code`, `granted`, `bankCode` và `accountNumber`. Đường dẫn này yêu cầu cookie Host và CSRF. Mã phiên dùng một lần và hết hạn sau 10 phút.
- Để thử tiếp nhận sự kiện, gửi POST vào `/api/v1/uc41/mock/sources/{sourceId}/connections/{connectionId}/webhook` với xác thực Host, CSRF và header `X-UC41-Mock-Key`. Body gồm `eventId`, `occurredAt` dạng ISO-8601 nếu biết và `manuallyHandled` cho tình huống đã xử lý thủ công. Kết quả là `ELIGIBLE_FOR_RECONCILIATION`, `MANUAL_REVIEW` hoặc `ALREADY_HANDLED`.
- Mock lưu dấu tiếp nhận và đánh giá kỹ thuật riêng. Sự kiện trùng trả lại kết quả đã lưu với `duplicate=true`, kể cả sau khi khắc phục liên kết cho cùng nguồn tiền. Kết nối Mock chỉ có hiệu lực để kiểm thử. Khả năng truy vấn lịch sử, thu hồi quyền thực tế, phí và điều kiện hỗ trợ ngân hàng phụ thuộc hợp đồng của provider được chọn.
