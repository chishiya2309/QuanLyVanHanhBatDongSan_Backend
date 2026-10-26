package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionSystemException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.PasswordResetServiceImpl;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordResetServiceTest {
    private final PasswordResetTransactionService transactions = mock(PasswordResetTransactionService.class);
    private final PasswordResetEmailService email = mock(PasswordResetEmailService.class);
    private final PasswordResetService service = new PasswordResetServiceImpl(transactions, email);

    @Test void commitFailureIsMaskedAndNeverSendsAnUncommittedLink() {
        when(transactions.issue("user@example.test")).thenThrow(new TransactionSystemException("commit failed"));
        assertDoesNotThrow(() -> service.requestReset(" USER@EXAMPLE.TEST "));
        verifyNoInteractions(email);
    }

    @Test void mailFailureIsMaskedWithoutRetryingOrInvalidatingAnyToken() {
        when(transactions.issue("user@example.test")).thenReturn(Optional.of(new PasswordResetTransactionService.IssuedReset("user@example.test", "raw")));
        doThrow(new IllegalStateException("mail unavailable")).when(email).send("user@example.test", "raw");
        assertDoesNotThrow(() -> service.requestReset("user@example.test"));
        verify(transactions).issue("user@example.test"); verifyNoMoreInteractions(transactions);
        verify(email).send("user@example.test", "raw"); verifyNoMoreInteractions(email);
    }

    @Test void ineligibleAccountNeverCallsEmailService() {
        when(transactions.issue("user@example.test")).thenReturn(Optional.empty());
        service.requestReset("user@example.test"); verifyNoInteractions(email);
    }
}
