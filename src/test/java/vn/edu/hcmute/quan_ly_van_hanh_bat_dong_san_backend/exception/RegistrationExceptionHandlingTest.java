package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import java.sql.SQLException;
import static org.junit.jupiter.api.Assertions.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.*;

class RegistrationExceptionHandlingTest {
    private final GlobalExceptionHandling handler = new GlobalExceptionHandling();
    private final ServletWebRequest request = new ServletWebRequest(
            new MockHttpServletRequest("POST", "/api/v1/auth/register-host"));

    @ParameterizedTest
    @CsvSource({
            "uk_hosts_business_email,email,Email đã được đăng ký",
            "uk_hosts_business_phone,phoneNumber,Số điện thoại đã được đăng ký",
            "uk_accounts_login_name_norm,email,Email đã được đăng ký"
    })
    void translatesKnownUniqueConstraintsWithoutExposingDatabaseDetails(String name, String field, String message) {
        var response = handler.handleDataIntegrityViolationException(databaseError("23505", name), request);
        assertEquals(409, response.getStatusCode().value());
        assertEquals(message, response.getBody().getFieldErrors().get(field));
        assertFalse(response.getBody().getMessage().contains("sensitive-detail"));
    }

    @Test
    void doesNotMisclassifyForeignKeyFailuresAsDuplicates() {
        var response = handler.handleDataIntegrityViolationException(databaseError("23503", "fk_host_account"), request);
        assertEquals(500, response.getStatusCode().value());
        assertEquals(FAILURE, response.getBody().getMessage());
        assertTrue(response.getBody().getFieldErrors().isEmpty());
    }

    @Test
    void hidesUnexpectedServerExceptionDetails() {
        assertEquals(FAILURE, handler.handleGenericException(new RuntimeException("sensitive-detail"), request).getMessage());
        var response = handler.handleValidationException(new IllegalArgumentException("sensitive-detail"), request);
        assertEquals(500, response.getStatusCode().value());
        assertEquals(FAILURE, response.getBody().getMessage());
    }

    private DataIntegrityViolationException databaseError(String state, String constraint) {
        return new DataIntegrityViolationException("sensitive-detail",
                new org.hibernate.exception.ConstraintViolationException("sensitive-detail",
                        new SQLException("sensitive-detail", state), constraint));
    }
}
