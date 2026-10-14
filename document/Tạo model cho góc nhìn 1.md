\# Xây dựng model Java cho góc nhìn 01



\## Tóm tắt



Tạo bốn JPA entity và ba service interface cho tài khoản, hồ sơ khách thuê, dựa trên :codex-file-citation{path="D:/Workspace/TLCN/output/pdf/Thiet\_ke\_OOP\_v3.pdf" purpose="source"} và đầy đủ thành viên trong \[01.puml](/D:/Workspace/TLCN/output/design-v3/puml/01.puml).



Theo lựa chọn đã chốt: hiện thực hành vi của entity, chưa triển khai service nghiệp vụ; hoãn các method cần entity thuộc góc nhìn khác.



\## Entity và kiểu hỗ trợ



\- Tạo `Account`, `Host`, `Customer`, `Vehicle` trong package `model` được chỉ định. Giữ đầy đủ thuộc tính và method của thiết kế; dùng `UUID`, `Instant` cho `createdAt`, `LocalDate` cho `birthDate`, `String` cho hash và URL.

\- Ánh xạ bảng `accounts`, `hosts`, `customers`, `vehicles`. `Host.account` bắt buộc và unique; `Customer.account` tùy chọn và unique; mỗi Customer thuộc đúng một Host; mỗi Vehicle thuộc đúng một Customer. Quan hệ hai chiều được đồng bộ khi tạo hoặc gắn đối tượng, dùng lazy loading.

\- Thêm `loginNameNorm` làm trường kỹ thuật: trim và chuyển chữ thường bằng `Locale.ROOT`, có unique constraint. Chuẩn hóa `identityNo` bằng trim/chữ hoa và đặt unique constraint `(host\_id, identity\_type, identity\_no)`; giấy tờ phải có đủ loại và số hoặc cùng bỏ trống. Email/SĐT Customer không unique.

\- Hiện thực `canLogin`, cập nhật thông tin, đổi password hash, khóa/mở khóa, cập nhật thương hiệu, liên kết tài khoản và cập nhật phương tiện. Ngăn gắn sai role, gắn một Account cho nhiều hồ sơ hoặc ghi đè liên kết đã có. Khóa Account giữ nguyên hồ sơ và phương tiện.

\- Dùng constructor bảo vệ bất biến và constructor không tham số `protected` cho JPA; cung cấp getter, tránh setter đại trà. Không dùng cascade remove hoặc orphan removal; chỉ cascade persist/merge từ Customer tới Vehicle. Không đưa mật khẩu/hash hoặc quan hệ vòng vào `toString`.

\- Thêm bốn enum vào `common`: `AccountRole {ADMIN, HOST, CUSTOMER}`, `AccountStatus {ACTIVE, LOCKED}`, `IdentityType {CCCD, PASSPORT}`, `VehicleType {MOTORBIKE, CAR, BICYCLE, OTHER}`.

\- Tạo record trong `model.dto`: `ProfileInfo`, `BrandInfo`, `Registration`, `PasswordChange`, `PasswordReset`, `CustomerInfo`, `VehicleInfo`, `Principal`, `ScopedQuery`. Lấy trường từ đặc tả đi kèm thiết kế; `Principal` và `ScopedQuery` chỉ là kiểu dữ liệu hỗ trợ. Cập nhật thông tin là thay thế toàn bộ nhóm trường; `null` xóa giá trị tùy chọn.



\## Service interface



Tạo trong package `service` được chỉ định, giữ tên và kiểu tham số/kết quả theo PUML:



| Interface | Method triển khai ở giai đoạn này |

|---|---|

| `AuthService` | `registerHost`, `provisionCustomerAccount`, `changePassword`, `requestReset`, `reset`, `updateProfile`, `setAccountStatus`, `listHosts`, `profile` |

| `CustomerService` | `create`, `update`, `saveVehicle`, `search` |

| `CustomerPortalService` | `profile` |



Ghi các chữ ký bị hoãn trong Javadoc: `login`, `logout`, `activeRentals`, `rentalHistory`, `currentRooms`, `contracts`, `invoices`, `payments`, `charges`. Không tạo class tham chiếu rỗng hoặc method trả dữ liệu giả.



Giao ước service ghi rõ: cấp tài khoản phải liên kết Customer hiện có; mật khẩu được kiểm tra/băm tại service; phạm vi Host/Customer lấy từ ngữ cảnh xác thực. Việc tạo Account và hồ sơ nguyên tử, kiểm tra quyền và bảo vệ ràng buộc xuyên bảng sẽ được thực hiện khi xây dựng service implementation.



\## Kiểm chứng và giới hạn



\- Tạo branch riêng `feature/account-customer-model`, giữ nguyên thay đổi hiện có của người dùng.

\- Kiểm thử nghiệp vụ: khóa/mở khóa; cập nhật không đổi định danh; Customer chưa có Account; liên kết đúng/sai role; chống liên kết trùng; đồng bộ quan hệ; chuẩn hóa tên đăng nhập và giấy tờ; cập nhật Vehicle giữ chủ sở hữu.

\- Chạy Maven compile và các unit test mới, không yêu cầu database. Đối chiếu thuộc tính, bội số quan hệ, nullable và unique constraint với thiết kế.

\- Chưa thêm repository, controller, service implementation, migration, phiên đăng nhập hay các model phòng/hợp đồng/tài chính.

\- Build hiện tại bị chặn bởi Spring Boot parent `4.1.1` chưa có trong Maven cache offline. `UserController` cũng có thay đổi kiểu trả về chưa khớp. Không tự sửa hai vấn đề này trong phạm vi model; báo riêng nếu chúng tiếp tục chặn kiểm chứng.



