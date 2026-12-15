package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateRoomRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateRoomRequest;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.Date;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.Locale;
import org.springframework.validation.FieldError;
import lombok.extern.slf4j.Slf4j;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChangePasswordMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PasswordResetMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandling {

    @ExceptionHandler(FundingFailure.class)
    public ResponseEntity<ErrorResponse> handleFundingFailure(FundingFailure failure, WebRequest request) {
        if (failure.getStatus().is5xxServerError()) {
            log.error("Financial request failed", failure);
        }
        ErrorResponse response = baseErrorResponse(failure.getStatus(), request);
        response.setMessage(failure.getMessage());
        response.setCode(failure.getCode());
        response.setFieldErrors(failure.getFieldErrors());
        return ResponseEntity.status(failure.getStatus()).header("Cache-Control", "no-store").body(response);
    }

    @ExceptionHandler(HostAccountFailure.class)
    public ResponseEntity<ErrorResponse> handleHostAccountFailure(HostAccountFailure failure, WebRequest request) {
        return ResponseEntity.status(failure.getStatus()).header("Cache-Control", "no-store")
                .body(hostAccountError(failure.getStatus(), failure.getMessage(), request));
    }

    @ExceptionHandler(PasswordResetFailure.class)
    public ResponseEntity<ErrorResponse> handlePasswordResetFailure(PasswordResetFailure failure, WebRequest request) {
        ErrorResponse response = baseErrorResponse(failure.getStatus(), request);
        response.setMessage(failure.getMessage());
        response.setFieldErrors(failure.getFieldErrors());
        return ResponseEntity.status(failure.getStatus()).header("Cache-Control", "no-store").body(response);
    }

    @ExceptionHandler(ProfileFailure.class)
    public ResponseEntity<ErrorResponse> handleProfileFailure(ProfileFailure failure, WebRequest request) {
        ErrorResponse response = baseErrorResponse(failure.getStatus(), request);
        response.setMessage(failure.getMessage());
        response.setFieldErrors(failure.getFieldErrors());
        return ResponseEntity.status(failure.getStatus()).header("Cache-Control", "no-store").body(response);
    }

    @ExceptionHandler(ChangePasswordFailure.class)
    public ResponseEntity<ErrorResponse> handleChangePasswordFailure(ChangePasswordFailure failure,
            WebRequest request) {
        ErrorResponse response = baseErrorResponse(failure.getStatus(), request);
        response.setMessage(failure.getMessage());
        response.setFieldErrors(failure.getFieldErrors());
        return ResponseEntity.status(failure.getStatus()).header("Cache-Control", "no-store").body(response);
    }

    @ExceptionHandler(org.springframework.web.multipart.MultipartException.class)
    public ResponseEntity<ErrorResponse> handleMultipartFailure(WebRequest request) {
        return handleProfileFailure(new ProfileFailure(BAD_REQUEST, ProfileMessages.IMAGE_FAILURE,
                Map.of("logo", ProfileMessages.IMAGE_FAILURE)), request);
    }

    @ExceptionHandler(org.springframework.web.multipart.support.MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(WebRequest request) {
        return handleProfileFailure(new ProfileFailure(BAD_REQUEST, ProfileMessages.FIELD_PROTECTED), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleInvalidBody(MethodArgumentNotValidException exception, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (isPasswordReset(request)) {
            var order = java.util.List.of("email", "token", "newPassword", "confirmPassword");
            exception.getBindingResult().getFieldErrors().stream()
                    .sorted(Comparator.comparingInt((FieldError error) -> order.indexOf(error.getField()))
                            .thenComparingInt(error -> "NotBlank".equals(error.getCode()) ? 0 : 1))
                    .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
            return fieldError(BAD_REQUEST, errors.isEmpty() ? PasswordResetMessages.INVALID_DATA
                    : errors.values().iterator().next(), errors, request);
        }
        if (isChangePassword(request)) {
            java.util.List<String> order = java.util.List.of("currentPassword", "newPassword", "confirmPassword");
            exception.getBindingResult().getFieldErrors().stream()
                    .sorted(Comparator.comparingInt((FieldError error) -> {
                        int idx = order.indexOf(error.getField());
                        return idx >= 0 ? idx : 99;
                    }).thenComparing(FieldError::getDefaultMessage))
                    .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
            String firstMessage = errors.isEmpty() ? ChangePasswordMessages.INVALID_DATA
                    : errors.values().iterator().next();
            return fieldError(BAD_REQUEST, firstMessage, errors, request);
        }
        exception.getBindingResult().getFieldErrors().stream()
                .sorted(Comparator.comparingInt((FieldError error) -> "NotBlank".equals(error.getCode()) ? 0 : 1)
                        .thenComparing(FieldError::getField)
                        .thenComparing(error -> String.valueOf(error.getDefaultMessage())))
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        Object target = exception.getBindingResult().getTarget();
        if (target instanceof CreateFloorRequest || target instanceof UpdateFloorRequest
                || target instanceof CreateRoomRequest || target instanceof UpdateRoomRequest) {
            String message = errors.values().stream().findFirst().orElse("Vui lòng kiểm tra lại thông tin phòng hoặc tầng.");
            return fieldError(BAD_REQUEST, message, errors, request);
        }
        return fieldError(BAD_REQUEST, isUc02(request)
                ? vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.INVALID_PAYLOAD
                : INVALID, errors, request);
    }

    @ExceptionHandler(AuthFailure.class)
    public ResponseEntity<ErrorResponse> handleAuthFailure(AuthFailure failure, WebRequest request) {
        ErrorResponse response = baseErrorResponse(failure.getStatus(), request);
        response.setMessage(failure.getMessage());
        return ResponseEntity.status(failure.getStatus()).body(response);
    }

    @ExceptionHandler(LogoutFailure.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse handleLogoutFailure(LogoutFailure failure, WebRequest request) {
        log.error("Logout failed: exceptionType={}", failure.getCause().getClass().getSimpleName());
        ErrorResponse response = baseErrorResponse(INTERNAL_SERVER_ERROR, request);
        response.setMessage(vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.LOGOUT_FAILURE);
        return response;
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleMalformedJson(org.springframework.http.converter.HttpMessageNotReadableException failure,
                                             WebRequest request) {
        if (failure.getMostSpecificCause() instanceof FieldValidationException invalid) {
            return handleFieldValidation(invalid, request);
        }
        if (isPasswordReset(request))
            return fieldError(BAD_REQUEST, PasswordResetMessages.INVALID_DATA, Map.of(), request);
        if (isProfile(request))
            return fieldError(BAD_REQUEST, ProfileMessages.FIELD_PROTECTED, Map.of(), request);
        if (isChangePassword(request))
            return fieldError(BAD_REQUEST, ChangePasswordMessages.INVALID_DATA, Map.of(), request);
        return fieldError(BAD_REQUEST, isUc02(request)
                ? vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.INVALID_PAYLOAD
                : INVALID, Map.of(), request);
    }

    @ExceptionHandler(FieldValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleFieldValidation(FieldValidationException exception, WebRequest request) {
        return fieldError(BAD_REQUEST, exception.getMessage(), exception.getFieldErrors(), request);
    }

    @ExceptionHandler(DuplicateResourceException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleDuplicateResource(DuplicateResourceException exception, WebRequest request) {
        ErrorResponse response = fieldError(CONFLICT, exception.getMessage(), exception.getFieldErrors(), request);
        if (PropertyMessages.FLOOR_LEVEL_DUPLICATE.equals(exception.getMessage())) response.setCode("FLOOR_LEVEL_DUPLICATE");
        return response;
    }

    @ExceptionHandler(ConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleConflictException(ConflictException exception, WebRequest request) {
        ErrorResponse response = baseErrorResponse(CONFLICT, request);
        if (PropertyMessages.FLOOR_VERSION_CONFLICT.equals(exception.getMessage())) {
            response.setCode("FLOOR_VERSION_CONFLICT");
            response.setIsStale(true);
        } else if (PropertyMessages.FLOOR_LEVEL_CHANGED.equals(exception.getMessage())) {
            response.setCode("FLOOR_LEVEL_CHANGED");
            response.setIsStale(true);
        } else if (PropertyMessages.ROOM_CODE_DUPLICATE.equals(exception.getMessage())) {
            response.setCode("ROOM_CODE_DUPLICATE");
        }
        response.setMessage(exception.getMessage());
        return response;
    }

    @ExceptionHandler({AreaOperationException.class, BuildingOperationException.class, PropertyOperationException.class})
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse handlePropertyOperationException(RuntimeException exception, WebRequest request) {
        log.error("Property operation failed: {}", exception.getMessage(), exception.getCause());
        ErrorResponse response = baseErrorResponse(INTERNAL_SERVER_ERROR, request);
        response.setMessage(exception.getMessage());
        return response;
    }

    private ErrorResponse fieldError(HttpStatus status, String message, Map<String, String> fields,
            WebRequest request) {
        ErrorResponse response = baseErrorResponse(status, request);
        response.setError(
                status == BAD_REQUEST && !isPasswordReset(request) ? "Invalid payload" : status.getReasonPhrase());
        response.setMessage(message);
        response.setFieldErrors(fields);
        return response;
    }

    @ExceptionHandler({ ConstraintViolationException.class, MissingServletRequestParameterException.class,
            IllegalArgumentException.class, MethodArgumentTypeMismatchException.class })
    @ApiResponses(value = {
            @ApiResponse(responseCode = "400", description = "Bad Request", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "Handle exception when the data invalid. (@RequestBody, @RequestParam)", summary = "Handle Bad Request", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 400,
                                "path": "/api/v1/...",
                                "error": "Invalid payload",
                                "message": "{data} must not be blank"
                            }
                            """)) })
    })

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ResponseEntity<ErrorResponse> handleValidationException(Exception e, WebRequest request) {
        if (isHostAccount(request)) {
            boolean invalidInput = e instanceof MethodArgumentTypeMismatchException
                    || e instanceof ConstraintViolationException
                    || e instanceof MissingServletRequestParameterException;
            HttpStatus status = invalidInput ? BAD_REQUEST : INTERNAL_SERVER_ERROR;
            return ResponseEntity.status(status).body(hostAccountError(status, invalidInput
                    ? HostAccountMessages.INVALID_DATA
                    : HostAccountRoutes.failureMessage(requestPath(request)), request));
        }
        if (isPasswordReset(request))
            return ResponseEntity.badRequest()
                    .body(fieldError(BAD_REQUEST, PasswordResetMessages.INVALID_DATA, Map.of(), request));
        if (isProfile(request))
            return handleProfileFailure(new ProfileFailure(BAD_REQUEST, ProfileMessages.FIELD_PROTECTED), request);
        if (isChangePassword(request))
            return ResponseEntity.badRequest()
                    .body(fieldError(BAD_REQUEST, ChangePasswordMessages.INVALID_DATA, Map.of(), request));
        if (isUc02(request)) {
            return ResponseEntity.badRequest().body(fieldError(BAD_REQUEST,
                    vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.INVALID_PAYLOAD, Map.of(),
                    request));
        }
        if (isRegistration(request)) {
            log.error("Host registration failed: exceptionType={}", e.getClass().getSimpleName());
            ErrorResponse response = baseErrorResponse(INTERNAL_SERVER_ERROR, request);
            response.setMessage(FAILURE);
            return ResponseEntity.status(INTERNAL_SERVER_ERROR).body(response);
        }
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setStatus(BAD_REQUEST.value());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));

        String message = e.getMessage();
        errorResponse.setError("Invalid Data");
        errorResponse.setMessage(message);

        return ResponseEntity.badRequest().body(errorResponse);
    }

    @ExceptionHandler({ ResourceNotFoundException.class, NoResourceFoundException.class,
            NoHandlerFoundException.class })
    @ApiResponses(value = {
            @ApiResponse(responseCode = "404", description = "Not Found", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "404 Response", summary = "Handle exception when resource not found", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 404,
                                "path": "/api/v1/...",
                                "error": "Not Found",
                                "message": "{data} not found"
                            }
                            """)) })
    })

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleResourceNotFoundException(Exception e, WebRequest request) {
        ErrorResponse errorResponse = new ErrorResponse();
        if (PropertyMessages.FLOOR_INVALID.equals(e.getMessage())) errorResponse.setCode("FLOOR_INVALID");
        if (PropertyMessages.BUILDING_NOT_FOUND_OR_FORBIDDEN.equals(e.getMessage())) errorResponse.setCode("BUILDING_UNAVAILABLE");
        if (e instanceof ResourceNotFoundException missing && missing.getField() != null) {
            errorResponse.setFieldErrors(Map.of(missing.getField(), missing.getMessage()));
        }
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(NOT_FOUND.value());
        errorResponse.setError(NOT_FOUND.getReasonPhrase());
        errorResponse.setMessage(e.getMessage());

        return errorResponse;
    }

    @ExceptionHandler(HttpServerErrorException.InternalServerError.class)
    @ApiResponses(value = {
            @ApiResponse(responseCode = "500", description = "Internal Server Error", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "500 Response", summary = "Handle exception when server error", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 500,
                                "path": "/api/v1/...",
                                "error": "Internal Server Error",
                                "message": "Connection timeout, please try again"
                            }
                            """)) })
    })

    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse handleInternalServerErrorException(HttpServerErrorException.InternalServerError e,
            WebRequest request) {
        if (isHostAccount(request))
            return hostAccountError(INTERNAL_SERVER_ERROR,
                    HostAccountRoutes.failureMessage(requestPath(request)), request);
        if (isPasswordReset(request))
            return fieldError(INTERNAL_SERVER_ERROR, PasswordResetMessages.FAILURE, Map.of(), request);
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(INTERNAL_SERVER_ERROR.value());
        errorResponse.setError(INTERNAL_SERVER_ERROR.getReasonPhrase());
        errorResponse.setMessage(isRegistration(request) ? FAILURE : e.getMessage());

        return errorResponse;
    }

    @ExceptionHandler(InvalidDataException.class)
    @ApiResponses(value = {
            @ApiResponse(responseCode = "409", description = "Conflict", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "409 Response", summary = "Handle exception when input data is conflicted", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 409,
                                "path": "/api/v1/...",
                                "error": "Conflict",
                                "message": "{data} exists. Please try again"
                            }
                            """)) })
    })
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleDuplicateKeyException(InvalidDataException e, WebRequest request) {
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(CONFLICT.value());
        errorResponse.setError(CONFLICT.getReasonPhrase());
        errorResponse.setMessage(e.getMessage());

        return errorResponse;
    }

    @ExceptionHandler(ReportExportLimitException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorResponse handleReportExportLimit(ReportExportLimitException ex, WebRequest request) {
        ErrorResponse response = baseErrorResponse(HttpStatus.UNPROCESSABLE_ENTITY, request);
        response.setMessage(ex.getMessage());
        return response;
    }

    @ExceptionHandler(BadRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleBadRequestException(BadRequestException e, WebRequest request) {
        ErrorResponse errorResponse = baseErrorResponse(HttpStatus.BAD_REQUEST, request);
        errorResponse.setMessage(e.getMessage());
        return errorResponse;
    }

    @ExceptionHandler(ServiceUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ErrorResponse handleServiceUnavailableException(ServiceUnavailableException e, WebRequest request) {
        ErrorResponse errorResponse = baseErrorResponse(HttpStatus.SERVICE_UNAVAILABLE, request);
        errorResponse.setMessage(e.getMessage());
        return errorResponse;
    }

    @ExceptionHandler({ AccessDeniedException.class })
    @ApiResponses(value = {
            @ApiResponse(responseCode = "403", description = "Forbidden", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "403 Response", summary = "Handle exception when access forbidden", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 403,
                                "path": "/api/v1/...",
                                "error": "Forbidden",
                                "message": "Access denied! {reason}"
                            }
                            """)) })
    })
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handleAccessDeniedException(AccessDeniedException e, WebRequest req) {
        if (isHostAccount(req))
            return hostAccountError(FORBIDDEN, HostAccountMessages.FORBIDDEN, req);
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(req.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(FORBIDDEN.value());
        errorResponse.setError(FORBIDDEN.getReasonPhrase());
        errorResponse.setMessage(e.getMessage());

        return errorResponse;
    }

    @ExceptionHandler({ InternalAuthenticationServiceException.class,
            org.springframework.security.authentication.BadCredentialsException.class })
    @ApiResponses(value = {
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = {
                    @Content(mediaType = APPLICATION_JSON_VALUE, examples = @ExampleObject(name = "401 Response", summary = "Handle exception when user not authenticated", value = """
                            {
                                "timestamp": "2023-10-19T06:07:35.321+00:00",
                                "status": 401,
                                "path": "/api/v1/...",
                                "error": "Unauthorized",
                                "message": "Username or password is incorrect"
                            }
                            """)) })
    })
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ErrorResponse handleAuthenticationException(WebRequest req) {
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(req.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(UNAUTHORIZED.value());
        errorResponse.setError(UNAUTHORIZED.getReasonPhrase());
        errorResponse.setMessage("Username or password is incorrect");

        return errorResponse;
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolationException(
            org.springframework.dao.DataIntegrityViolationException e, WebRequest request) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && violation.getConstraintName() != null) {
                String name = violation.getConstraintName().toLowerCase(Locale.ROOT);
                if (name.contains("uk_floor_building_level")) {
                    ErrorResponse response = baseErrorResponse(CONFLICT, request);
                    response.setCode("FLOOR_LEVEL_DUPLICATE");
                    response.setMessage(PropertyMessages.FLOOR_LEVEL_DUPLICATE);
                    response.setFieldErrors(Map.of("level", PropertyMessages.FLOOR_LEVEL_DUPLICATE));
                    return ResponseEntity.status(CONFLICT).body(response);
                }
                if (name.contains("uk_room_floor_code")) {
                    ErrorResponse response = baseErrorResponse(CONFLICT, request);
                    response.setCode("ROOM_CODE_DUPLICATE");
                    response.setMessage(PropertyMessages.ROOM_CODE_DUPLICATE);
                    return ResponseEntity.status(CONFLICT).body(response);
                }
            }
        }
        if (isHostAccount(request))
            return ResponseEntity.internalServerError().body(hostAccountError(INTERNAL_SERVER_ERROR,
                    HostAccountRoutes.failureMessage(requestPath(request)), request));
        // Commit failures escape RoomServiceImpl's try/catch. Unknown persistence
        // failures are server failures; known duplicate room/floor constraints above remain 409.
        if (isRoomCreation(request)) {
            ErrorResponse response = baseErrorResponse(INTERNAL_SERVER_ERROR, request);
            response.setMessage(PropertyMessages.ROOM_CREATE_FAILED);
            return ResponseEntity.internalServerError().header("Cache-Control", "no-store").body(response);
        }
        if (isPasswordReset(request))
            return handlePasswordResetFailure(
                    new PasswordResetFailure(INTERNAL_SERVER_ERROR, PasswordResetMessages.FAILURE, Map.of()), request);
        if (isProfile(request))
            return handleProfileFailure(new ProfileFailure(INTERNAL_SERVER_ERROR, ProfileMessages.SAVE_FAILURE),
                    request);
        if (isChangePassword(request)) {
            ErrorResponse response = baseErrorResponse(INTERNAL_SERVER_ERROR, request);
            response.setMessage(ChangePasswordMessages.CHANGE_PASSWORD_FAILURE);
            return ResponseEntity.status(INTERNAL_SERVER_ERROR).body(response);
        }
        if (request.getDescription(false).equals("uri=/api/v1/auth/google/register")) {
            Map<String, String> errors = duplicateFields(e);
            if (!errors.isEmpty()) return ResponseEntity.status(CONFLICT)
                    .body(fieldError(CONFLICT, errors.values().iterator().next(), errors, request));
        }
        if (isUc02(request)) {
            boolean conflict = isConflict(e);
            ErrorResponse response = baseErrorResponse(conflict ? CONFLICT : INTERNAL_SERVER_ERROR, request);
            response.setMessage(conflict
                    ? vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.GOOGLE_CONFLICT
                    : vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.LOGIN_FAILURE);
            return ResponseEntity.status(response.getStatus()).body(response);
        }
        if (isRegistration(request)) {
            Map<String, String> errors = duplicateFields(e);
            if (!errors.isEmpty()) {
                return ResponseEntity.status(CONFLICT)
                        .body(fieldError(CONFLICT, errors.values().iterator().next(), errors, request));
            }
            log.error("Host registration persistence failed: exceptionType={}", e.getClass().getSimpleName());
            ErrorResponse response = baseErrorResponse(INTERNAL_SERVER_ERROR, request);
            response.setMessage(FAILURE);
            return ResponseEntity.status(INTERNAL_SERVER_ERROR).body(response);
        }
        log.warn("Data integrity violation: uri={}, cause={}", request.getDescription(false), e.getMostSpecificCause().getMessage());
        ErrorResponse errorResponse = baseErrorResponse(HttpStatus.BAD_REQUEST, request);
        errorResponse.setMessage("Dữ liệu không hợp lệ hoặc đã tồn tại. Vui lòng kiểm tra lại.");
        return ResponseEntity.badRequest().body(errorResponse);
    }

    private static boolean isConflict(DataIntegrityViolationException e) {
        boolean conflict = false;
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())
                    && ("uk_external_provider_subject".equals(violation.getConstraintName())
                            || "uk_external_account_provider".equals(violation.getConstraintName())))
                conflict = true;
        }
        return conflict;
    }

    private boolean isRoomCreation(WebRequest request) {
        return request instanceof org.springframework.web.context.request.ServletWebRequest servlet
                && "POST".equals(servlet.getRequest().getMethod())
                && requestPath(request).matches("/api/v1/buildings/[^/]+/rooms");
    }

    @ExceptionHandler(Exception.class)
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse handleGenericException(Exception e, WebRequest request) {
        if (isRoomCreation(request)) {
            ErrorResponse response = baseErrorResponse(INTERNAL_SERVER_ERROR, request);
            response.setMessage(PropertyMessages.ROOM_CREATE_FAILED);
            return response;
        }
        if (isHostAccount(request)) {
            log.error("Host account operation failed: exceptionType={}", e.getClass().getSimpleName());
            return hostAccountError(INTERNAL_SERVER_ERROR, HostAccountRoutes.failureMessage(requestPath(request)),
                    request);
        }
        ErrorResponse errorResponse = baseErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, request);
        log.error("Request failed: exceptionType={}, message={}", e.getClass().getSimpleName(), e.getMessage(), e);
        errorResponse.setMessage(isPasswordReset(request) ? PasswordResetMessages.FAILURE
                : isProfile(request) ? ProfileMessages.SAVE_FAILURE
                        : isLogout(request)
                                ? vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.LOGOUT_FAILURE
                                : isChangePassword(request) ? ChangePasswordMessages.CHANGE_PASSWORD_FAILURE
                                        : isRegistration(request) ? FAILURE
                                                : isUc02(request)
                                                        ? vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.LOGIN_FAILURE
                                                        : "Có lỗi hệ thống xảy ra. Vui lòng thử lại sau.");
        return errorResponse;
    }

    private ErrorResponse hostAccountError(HttpStatus status, String message, WebRequest request) {
        ErrorResponse response = baseErrorResponse(status, request);
        response.setMessage(message);
        return response;
    }

    private boolean isHostAccount(WebRequest request) {
        return HostAccountRoutes.matches(requestPath(request));
    }

    private String requestPath(WebRequest request) {
        if (request instanceof org.springframework.web.context.request.ServletWebRequest servlet) {
            var http = servlet.getRequest();
            return http.getRequestURI().substring(http.getContextPath().length());
        }
        return request.getDescription(false).replace("uri=", "");
    }

    private boolean isRegistration(WebRequest request) {
        return request.getDescription(false).equals("uri=/api/v1/auth/register-host");
    }

    private boolean isUc02(WebRequest request) {
        return !isPasswordReset(request) && !isRegistration(request) && !isLogout(request) && !isChangePassword(request)
                && request.getDescription(false).startsWith("uri=/api/v1/auth/");
    }

    private boolean isLogout(WebRequest request) {
        return request.getDescription(false).equals("uri=/api/v1/auth/logout");
    }

    private boolean isChangePassword(WebRequest request) {
        return request.getDescription(false).equals("uri=/api/v1/auth/change-password");
    }

    private boolean isProfile(WebRequest request) {
        return request.getDescription(false).equals("uri=/api/v1/profile");
    }

    private boolean isPasswordReset(WebRequest request) {
        String path = request.getDescription(false);
        return path.equals("uri=/api/v1/auth/forgot-password") || path.equals("uri=/api/v1/auth/reset-password")
                || path.equals("uri=/api/v1/auth/reset-password/validate");
    }

    private Map<String, String> duplicateFields(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState()) && violation.getConstraintName() != null) {
                String name = violation.getConstraintName().toLowerCase(Locale.ROOT);
                if (name.contains("uk_hosts_business_email") || name.contains("uk_accounts_login_name_norm")) {
                    return Map.of("email", DUPLICATE_EMAIL);
                }
                if (name.contains("uk_hosts_business_phone")) {
                    return Map.of("phoneNumber", DUPLICATE_PHONE);
                }
            }
        }
        return Map.of();
    }

    private ErrorResponse baseErrorResponse(HttpStatus status, WebRequest request) {
        ErrorResponse errorResponse = new ErrorResponse();
        errorResponse.setTimestamp(new Date());
        errorResponse.setPath(request.getDescription(false).replace("uri=", ""));
        errorResponse.setStatus(status.value());
        errorResponse.setError(status.getReasonPhrase());
        return errorResponse;
    }
}
