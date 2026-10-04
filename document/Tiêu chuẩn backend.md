- 1. Bảo mật API
+ Chỉ dùng giao thức HTTPS
+ Tất cả API chỉ cho phép qua cổng duy nhất
+ Đối với thông tin nhạy cảm cần mã hóa
+ Thực hiện phân quyền cho mỗi user
+ Cơ chế mã hóa mật khẩu: hệ thống sẽ không lưu trữ mật khẩu của người dùng ở dạng văn bản thuần túy, mà nó sẽ sử dụng hàm băm mật khẩu để tăng mức độ bảo mật của hệ thống
- 2. Tiêu chuẩn RESTful API
+ 2.1. Quy ước đặt tên: dùng camelCase cho tên API, ví dụ: getUserInfo, updateUserProfile
+ 2.2. Các tham số của API (Payload)
Để thống nhất và dễ dàng quản lý, các tham số của API sẽ được đặt trong một đối tượng JSON duy nhất. Ví dụ:
```json
{
  "userId": "12345",
  "userName": "JohnDoe",
  "email": "hungle@gmail.com"
  "address": {
    "street": "123 Main St",
    "city": "Hanoi",
    "country": "Vietnam"
  }
}
+ 2.3. Cấu trúc tham số đầu ra của API
Các API response cần có cấu trúc rõ ràng, dễ hiểu và thống nhất. Ví dụ:
- POST /user/add (tạo mới)
```json
{
    "status": 201,
    "message": "Add user successfully",
    "data": {
        "userId": "12345",
        "userName": "JohnDoe",
        "email": "
}

- PUT /user/update (update record)
```json
{
    "status": 202,
    "message": "Update user successfully",
    data: null
}

- PATCH /user/{id}?enable=false (update 1 phần record)
```json
{
    "status": 204,
    "message": "Deactivate user successfully",
    data: null
}

- DELETE /user/{id} (xóa record)
```json
{
    "status": 205,
    "message": "Delete user successfully",
    data: null
}

- GET /user/{id}
```json
{
    "status": 200,
    "message": "Get user successfully",
    "data": {
        "userId": "12345",
        "userName": "JohnDoe",
        "email": "lequanghung.work@gmail.com"
}

+ 2.4 Chuyển tiếp khi có API gặp lỗi (Error Forward)
Khi thông báo cho người dùng về lỗi request API nội dung phản hồi trả về cấu trúc sau:
400 BAD_REQUEST: Máy chủ không thể hoặc sẽ không xử lý yêu cầu do lỗi từ phía máy khách (client error, ví dụ: cú pháp không hợp lệ, dữ liệu gửi lên sai định dạng).

401 UNAUTHORIZED: Yêu cầu chưa được hoàn thành do thiếu hoặc không hợp lệ thông tin xác thực (authentication).

403 FORBIDDEN: Máy chủ hiểu yêu cầu nhưng từ chối thực hiện (người dùng đã xác thực nhưng không đủ quyền hạn/authorization).

404 NOT_FOUND: Máy chủ không tìm thấy tài nguyên được yêu cầu.

406 NOT_ACCEPTABLE: Máy chủ không thể tạo phản hồi khớp với các tiêu chí định dạng nội dung mà client chấp nhận (thường liên quan đến header Accept).

409 CONFLICT: Xảy ra xung đột giữa yêu cầu và trạng thái hiện tại của tài nguyên đích (ví dụ: tạo trùng khóa chính, xung đột phiên bản/version control).

500 INTERNAL_SERVER_ERROR: Máy chủ gặp phải lỗi nội bộ không mong muốn khiến nó không thể hoàn thành yêu cầu.

502 BAD_GATEWAY: Máy chủ (khi đóng vai trò là gateway/proxy) nhận được phản hồi không hợp lệ từ máy chủ ngược dòng (upstream server).

503 SERVICE_UNAVAILABLE: Máy chủ hiện chưa sẵn sàng xử lý yêu cầu (thường do quá tải hoặc đang bảo trì tạm thời).
504 GATEWAY_TIMEOUT: Mã phản hồi lỗi máy chủ cho biết máy chủ (khi đóng vai trò là một cổng trung gian/gateway hoặc proxy) đã không nhận được phản hồi kịp thời (bị timeout) từ máy chủ ngược tuyến (upstream server) mà nó cần liên lạc để hoàn thành yêu cầu.

2.5. Đánh số phiên bản cho API (API version)
Để thuận tiện cho việc nâng cấp và bảo trì, mỗi API sẽ được đánh số phiên bản. Ví dụ: v1, v2, v3. Khi có thay đổi lớn hoặc không tương thích ngược, cần tạo một phiên bản mới của API.
@GetMapping(path = "/welcome, headers = "apiVersion=v1.0")
public String welcome() {
    return "Welcome";
}

2.6. Mã phản hồi của API (Response Status Code)
200 OK: Yêu cầu đã thành công. Phản hồi này thường mang theo dữ liệu và có thể được lưu trữ vào bộ nhớ đệm (cache).   
201 CREATED: Yêu cầu đã thành công và dẫn đến việc khởi tạo thành công một tài nguyên mới (thường dùng sau các thao tác POST).   
202 ACCEPTED: Yêu cầu đã được tiếp nhận để xử lý nhưng chưa hoàn tất hoặc chưa bắt đầu (thường áp dụng cho các tác vụ bất đồng bộ / asynchronous background jobs). Kết quả cuối cùng chưa đảm bảo sẽ thực hiện thành công.   
204 NO_CONTENT: Yêu cầu đã xử lý thành công nhưng không cần trả về nội dung trong phần thân (body), client không cần điều hướng khỏi view hiện tại (thường gặp trong các thao tác DELETE hoặc cập nhật không cần data trả về).   
205 RESET_CONTENT: Yêu cầu đã thành công và client nên thiết lập lại giao diện/trạng thái tài liệu (ví dụ: làm mới giao diện, reset/xóa trắng form nhập liệu).

400 BAD_REQUEST: Máy chủ không thể hoặc từ chối xử lý yêu cầu do lỗi xuất phát từ phía client (sai cú pháp, sai kiểu dữ liệu, thiếu tham số bắt buộc).   
401 UNAUTHORIZED: Yêu cầu bị từ chối do thiếu hoặc không hợp lệ thông tin xác thực danh tính (Authentication).   
403 FORBIDDEN: Máy chủ hiểu yêu cầu và đã xác thực người dùng, nhưng từ chối cấp quyền truy cập tài nguyên (Authorization).   
404 NOT_FOUND: Không tìm thấy tài nguyên được yêu cầu trên hệ thống.

406 NOT_ACCEPTABLE: Mã phản hồi lỗi máy khách cho biết máy chủ không thể tạo phản hồi khớp với danh sách các giá trị có thể chấp nhận được xác định trong tiêu đề đàm phán nội dung chủ động của yêu cầu (ví dụ: header Accept) và máy chủ không sẵn lòng cung cấp đại diện mặc định.   
409 CONFLICT: Mã trạng thái phản hồi xung đột HTTP 409 cho biết yêu cầu xung đột với trạng thái hiện tại của tài nguyên đích.   
500 INTERNAL_SERVER_ERROR: Mã phản hồi lỗi máy chủ cho biết máy chủ gặp phải tình trạng không mong muốn khiến máy chủ không thể thực hiện yêu cầu.   
502 BAD_GATEWAY: Mã phản hồi lỗi máy chủ cho biết máy chủ, trong khi hoạt động như một cổng hoặc proxy, đã nhận được phản hồi không hợp lệ từ máy chủ ngược dòng.   
503 SERVICE_UNAVAILABLE: Mã phản hồi lỗi máy chủ cho biết máy chủ chưa sẵn sàng xử lý yêu cầu.   
504 GATEWAY_TIMEOUT: Mã phản hồi lỗi máy chủ cho biết máy chủ, trong khi đóng vai trò là cổng hoặc proxy, đã không nhận được phản hồi kịp thời từ máy chủ ngược tuyến mà nó cần để hoàn thành yêu cầu.

2.7. Tài lieu hoa API (API Documentation) 
Các công cụ tài liệu hóa API phổ biến: Postman, Swagger, OpenAPI, Excel.   Vai trò của việc viết tài liệu API: Cần thiết cho quá trình chuyển giao công việc giữa đội ngũ Backend và Frontend, đồng thời phục vụ việc bàn giao sản phẩm/tài liệu kỹ thuật cho khách hàng.   Lý do đề xuất sử dụng OpenAPI:Dễ dàng tích hợp.   Dễ dàng cấu hình.   Dễ sử dụng.   Khả năng đồng bộ ngay lập tức sau khi các API được tạo mới hoặc cập nhật. 

2.8. Đường dẫn API (Path/Routes)
Ví dụ:
- GET /api/v1/user
- GET /api/v1/user/{userId}
- GET /api/v1/user/{userId}/orders
- GET /api/v1/user/{userId}/orders?orderId=1
- POST /api/v1/user
- PUT /api/v1/user/{userId}
- PATCH /api/v1/user/{userId}
- DELETE /api/v1/user/{userId}