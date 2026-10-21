# Danh sách file UC02

Branch: feature/uc02-login. Danh sách này không bao gồm target, cache, binary PostgreSQL tạm hoặc tài liệu docs/ai-prompts có sẵn của người dùng.

## Chỉnh sửa trong repository

- `pom.xml`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/config/OpenApiConfig.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/config/SecurityConfig.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/controller/AuthController.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/exception/GlobalExceptionHandling.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/dto/ScopedQuery.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/repository/AccountRepository.java`
- `src/main/resources/application.yaml`
- `src/test/resources/application.properties`

## Tạo mới trong repository

- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/config/SwaggerCsrfTransformer.java`
- `src/main/resources/swagger/csrf-interceptor.js`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/SwaggerCsrfTest.java`
- `src/test/js/swagger-csrf.test.cjs`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/AuthConfigurationTest.java`
- `docs/UC02-files.md`
- `docs/UC02-verification.md`
- `docs/UC02.md`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/common/AuthMessages.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/common/ExternalAuthProvider.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/config/AuthProperties.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/config/GoogleOAuthConfig.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/config/JwtConfig.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/controller/request/LoginRequest.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/controller/response/AuthenticatedUserResponse.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/exception/AuthFailure.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/AuthSession.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/dto/ResourceScope.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/dto/SessionIdentity.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/ExternalIdentity.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/PendingExternalLogin.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/RefreshTokenHistory.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/repository/AuthSessionRepository.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/repository/ExternalIdentityRepository.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/repository/PendingExternalLoginRepository.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/repository/RefreshTokenHistoryRepository.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/security/AuthCookies.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/security/ExpiringAuthorizationRequests.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/security/GoogleLoginHandlers.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/security/SecurityErrors.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/security/SessionActivityInterceptor.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/security/UserActivity.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/AuthenticationService.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/AuthorizationService.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/JwtService.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/RefreshTokens.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/SessionGrant.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/SessionMaintenance.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/SessionService.java`
- `src/main/resources/db/migration/V2__authentication_sessions.sql`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/AuthApiTest.java`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/AuthTestConfiguration.java`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/CsrfTestClient.java`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/FakeOidcProvider.java`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/GoogleOidcFlowTest.java`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/MutableClock.java`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/PostgresAuthIT.java`
- `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/auth/SessionPolicyTest.java`
- `src/test/resources/keys/test-private.pem`
- `src/test/resources/keys/test-public.pem`

## Chỉnh sửa sơ đồ ngoài repository Backend

- `D:/Workspace/TLCN/output/design-v3/puml/01.puml`
- `D:/Workspace/TLCN/output/design-v3/puml/02.puml`

## Giữ nguyên các thành phần cốt lõi

- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/Account.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/Host.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/Customer.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/Vehicle.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/common/AccountRole.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/common/AccountStatus.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/AuthService.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/HostRegistrationService.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/service/impl/HostRegistrationServiceImpl.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/repository/HostRepository.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/controller/request/HostRegistrationRequest.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/controller/response/ApiResponse.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/controller/response/HostRegistrationResponse.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/exception/ErrorResponse.java`
- `src/main/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/model/dto/Principal.java`
- `src/main/resources/db/migration/V1__host_registration.sql`
- `src/main/resources/application-dev.yaml`, `application-test.yaml`, `application-prod.yaml`
- Toan bo file test UC01/model da ton tai; chi application.properties cua test duoc bo sung cau hinh UC02.
- `docs/ai-prompts/` va cac tai lieu/thiet ke khac cua nguoi dung.
