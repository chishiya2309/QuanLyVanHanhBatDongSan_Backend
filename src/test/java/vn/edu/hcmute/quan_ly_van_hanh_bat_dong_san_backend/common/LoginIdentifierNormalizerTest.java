package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class LoginIdentifierNormalizerTest {

    @ParameterizedTest
    @CsvSource({
            "'0901234567', '0901234567'",
            "'  090 123 4567  ', '0901234567'",
            "'090-123.4567', '0901234567'",
            "'+84901234567', '0901234567'",
            "'+84 901 234 567', '0901234567'",
            "'84901234567', '0901234567'",
            "'0084 388 111 222', '0388111222'",
            "'(+84) 701-234-567', '0701234567'",
            "'  User@Example.COM  ', 'user@example.com'"
    })
    void normalizeForLookupHandlesPhoneFormatsAndEmails(String input, String expected) {
        assertEquals(expected, LoginIdentifierNormalizer.normalizeForLookup(input));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0901234567",
            "+84 987 654 321",
            "84351234567",
            "058.123.4567",
            "079-123-4567"
    })
    void validVietnamesePhonesAreRecognized(String phone) {
        assertTrue(LoginIdentifierNormalizer.isValidVietnamesePhone(phone));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "0123456789",
            "090123456",
            "09012345678",
            "user@example.com",
            "abc0901234567"
    })
    void invalidVietnamesePhonesAreRejected(String input) {
        assertFalse(LoginIdentifierNormalizer.isValidVietnamesePhone(input));
    }

    @Test
    void nullReturnsNull() {
        assertNull(LoginIdentifierNormalizer.normalizeForLookup(null));
        assertFalse(LoginIdentifierNormalizer.isValidVietnamesePhone(null));
    }
}
