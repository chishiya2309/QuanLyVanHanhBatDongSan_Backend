# UC01 Đăng ký tài khoản Host

Endpoint: `POST /api/v1/auth/register-host`, công khai, không yêu cầu OTP hoặc đăng nhập. Dùng lại `Account`, `Host`, các enum, `SecurityConfig`, `ErrorResponse` và `GlobalExceptionHandling`. Không hiện thực giả các chức năng khác của interface `AuthService`.

Service tuân theo cấu trúc interface và implementation: `service/HostRegistrationService.java` chỉ khai báo hợp đồng; `service/impl/HostRegistrationServiceImpl.java` chứa xử lý, `@Service` và `@Transactional`. Controller inject interface.

## Hợp đồng dữ liệu

```json
{
  "fullName": "Nguyễn Văn An",
  "email": "host@example.com",
  "phoneNumber": "+84901234567",
  "password": "  Password123  ",
  "confirmPassword": "  Password123  "
}
```

- Account chỉ lưu thông tin xác thực, vai trò, trạng thái và định danh. Email chuẩn hóa được dùng làm loginName, không thêm trường username vào form.
- Dùng ba trường hiện có trên Host: fullName → businessName, email → businessEmail, phoneNumber → businessPhone. Không thêm cột họ tên/email/điện thoại vào Account hoặc tạo một entity HostProfile trùng với Host. Email/điện thoại của Host là NOT NULL và UNIQUE; không áp dụng ràng buộc này lên dữ liệu liên hệ Customer.
- Trim họ tên, email, số điện thoại; email lowercase với Locale.ROOT.
- Password và confirmPassword giữ nguyên, kể cả khoảng trắng đầu/cuối. So khớp chính xác; BCrypt strength 12. Xác nhận không được lưu. Chuỗi chỉ chứa khoảng trắng vẫn bị NotBlank từ chối.
- Điện thoại nhận di động Việt Nam nội địa theo `^0[35789][0-9]{8}$` hoặc cú pháp quốc tế E.164: dấu +, chữ số đầu 1–9, tổng 2–15 chữ số. Trim đầu/cuối và chuẩn hóa số nội địa trước validation, kiểm tra trùng và lưu: `0347983243` → `+84347983243`, `0989897676` → `+84989897676`. Hai dạng của cùng một số là cùng định danh. Giữ hỗ trợ số quốc tế như `+14155552671`; không nhận khoảng trắng/dấu phân cách bên trong hoặc số bàn nội địa. Kiểm tra cú pháp không xác minh số đã được cấp hay quyền sở hữu số.
- Password tối thiểu 8 ký tự theo Size. Kiểm tra thêm giới hạn 72 byte UTF-8 của BCrypt trước khi băm, không cắt ngầm mật khẩu. Lỗi vượt giới hạn: “Mật khẩu không được vượt quá 72 byte UTF-8”.
- Mỗi trường rỗng chỉ có lỗi bắt buộc: advice ưu tiên NotBlank trên cùng trường; các trường khác vẫn được báo lỗi định dạng trong cùng phản hồi.
- Tạo Account HOST/ACTIVE và Host liên kết trong một transaction. Kiểm tra trùng trước khi ghi và dùng unique constraint để bảo vệ request cạnh tranh. Lỗi lưu Host rollback cả Account đã flush.

## JSON response

Thông báo lấy theo đặc tả UC01, thay vì các câu khác trong JSON minh họa cuối yêu cầu.

201 Created:

```json
{
  "status": 201,
  "message": "Đăng ký tài khoản Host thành công",
  "data": null
}
```

400 Bad Request:

```json
{
  "timestamp": "2026-10-18T06:07:35.321Z",
  "status": 400,
  "path": "/api/v1/auth/register-host",
  "error": "Invalid payload",
  "message": "Thông tin đăng ký không hợp lệ",
  "fieldErrors": {
    "phoneNumber": "Số điện thoại không hợp lệ",
    "password": "Mật khẩu phải có tối thiểu 8 ký tự"
  }
}
```

409 Conflict:

```json
{
  "timestamp": "2026-10-18T06:07:35.321Z",
  "status": 409,
  "path": "/api/v1/auth/register-host",
  "error": "Conflict",
  "message": "Email đã được đăng ký",
  "fieldErrors": {"email": "Email đã được đăng ký"}
}
```

Nếu cả hai định danh trùng, fieldErrors chứa cả email và phoneNumber, message là “Thông tin đăng ký đã tồn tại”. Chỉ lỗi unique định danh được chuyển thành 409; lỗi lưu khác trả 500.

500 Internal Server Error:

```json
{
  "timestamp": "2026-10-18T06:07:35.321Z",
  "status": 500,
  "path": "/api/v1/auth/register-host",
  "error": "Internal Server Error",
  "message": "Đăng ký không thành công. Vui lòng thử lại sau",
  "fieldErrors": {}
}
```

Service/advice chỉ log UUID hoặc loại exception. Không log request, mật khẩu, hash hoặc exception message. Request có toString che dữ liệu; mật khẩu write-only, hash bị loại khỏi JSON. Không trả entity ở endpoint.

## Chạy và kiểm thử

Dự án giữ Java 25, Spring Boot 4.1.1, PostgreSQL và Flyway. Dùng JDK 25 trở lên:

```shell
mvn test
mvn spring-boot:run
```

Cấu hình datasource qua môi trường như dự án hiện tại. Swagger khi bật: `/swagger-ui/index.html`, schema: `/v3/api-docs`. Endpoint đăng ký được đánh dấu không yêu cầu bearer token.

Migration V1 tạo schema cho database mới, giữ dữ liệu cá nhân ở hosts. Với database cũ chưa có lịch sử Flyway: sao lưu và đối chiếu schema; chuẩn hóa/backfill các trường từ dữ liệu thật và giải quyết trùng trước khi operator chủ động baseline ở version 0. Không tự bật baseline-on-migrate, không tạo định danh giả hoặc tự xóa tài khoản cũ. Migration cố ý thất bại nếu còn hồ sơ thiếu hoặc sai chuẩn.

Test mặc định dùng database H2 độc lập ở PostgreSQL mode, tắt Flyway, không gọi datasource dev/prod. Kiểm thử gồm API qua Spring Security/MockMvc, lỗi trường, BCrypt, hai request cạnh tranh và rollback khi INSERT Host lỗi. Kiểm tra migration/PostgreSQL thực tế cần database PostgreSQL riêng.
