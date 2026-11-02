package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.core.JacksonException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.AssetController;
import java.time.Clock;
import java.util.Date;
import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.*;

/** Asset advice for UC17/UC18 takes precedence without changing other use cases' error contracts. */
@RestControllerAdvice(assignableTypes = AssetController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
@Slf4j
public class AssetExceptionHandling {
    private final Clock clock;

    @ExceptionHandler(AssetFailure.class)
    public ResponseEntity<ErrorResponse> business(AssetFailure failure, HttpServletRequest request) {
        return error(failure.getStatus(), failure.getMessage(), failure.getFieldErrors(), request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> unreadable(HttpMessageNotReadableException failure, HttpServletRequest request) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof JacksonException mapping && !mapping.getPath().isEmpty()) {
                String field = mapping.getPath().getLast().getPropertyName();
                if (field != null && java.util.Set.of("name", "purchaseValue", "condition", "note", "roomId", "sourcePlacementId").contains(field)) {
                    String message = switch (field) {
                        case "purchaseValue" -> VALUE_INVALID;
                        case "condition" -> CONDITION_INVALID;
                        default -> INVALID_DATA;
                    };
                    return error(HttpStatus.BAD_REQUEST, message, Map.of(field, message), request);
                }
            }
        }
        return error(HttpStatus.BAD_REQUEST, INVALID_DATA, Map.of(), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> parameter(MethodArgumentTypeMismatchException failure, HttpServletRequest request) {
        String field = failure.getName();
        String message = switch (field) {
            case "page" -> PAGE_INVALID;
            case "size" -> SIZE_INVALID;
            default -> INVALID_DATA;
        };
        return error(HttpStatus.BAD_REQUEST, message, Map.of(field, message), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> forbidden(HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, FORBIDDEN, Map.of(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpected(Exception failure, HttpServletRequest request) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException constraint
                    && java.util.Set.of("ex_asset_placements_no_overlap", "ck_asset_placements_time")
                    .contains(constraint.getConstraintName() == null ? "" : constraint.getConstraintName()))
                return error(HttpStatus.CONFLICT, PLACEMENT_TIME_INVALID, Map.of(), request);
        }
        // Includes exceptions raised by the transaction proxy during flush/commit.
        log.error("Asset operation failed: exceptionType={}", failure.getClass().getSimpleName());
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return error(HttpStatus.INTERNAL_SERVER_ERROR,
                AssetRoutes.failureMessage(request.getMethod(), path), Map.of(), request);
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String message, Map<String, String> fields,
                                               HttpServletRequest request) {
        var response = new ErrorResponse();
        response.setTimestamp(Date.from(clock.instant()));
        response.setStatus(status.value());
        response.setPath(request.getRequestURI());
        response.setError(status.getReasonPhrase());
        response.setMessage(message);
        response.setFieldErrors(fields);
        return ResponseEntity.status(status).header("Cache-Control", "no-store").body(response);
    }
}
