package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.PasswordResetProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.DeliveryPayload;

import java.net.SocketTimeoutException;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class BrevoInvoiceDeliveryTest {
    private static final String ORIGIN = "https://mail.example.test";
    private static final String ENDPOINT = ORIGIN + "/v3/smtp/email";
    private static final String ADDRESS = "recipient@example.test";
    private final RestClient.Builder builder = RestClient.builder().baseUrl(ORIGIN);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final PasswordResetProperties settings = new PasswordResetProperties(null,
        new PasswordResetProperties.Brevo("test-key", "sender@example.test", null, null, null, null));

    @Test
    void trimsRecipientAndOnlyAttachesQrWhenPresent() {
        var sender = new BrevoInvoiceDispatchEmailSender(builder.build(), settings);
        server.expect(requestTo(ENDPOINT)).andExpect(header("api-key", "test-key"))
            .andExpect(jsonPath("$.to[0].email").value(ADDRESS))
            .andExpect(jsonPath("$.attachment[0].content").value("YWJj"))
            .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(ENDPOINT)).andExpect(jsonPath("$.attachment").doesNotExist())
            .andRespond(withStatus(HttpStatus.OK));
        assertThrows(IllegalArgumentException.class, () -> sender.send(" ", "Bill", "Body", "Body", null));
        sender.send(" " + ADDRESS + " ", "Bill", "Body", "Body", "YWJj");
        assertThrows(IllegalStateException.class, () -> sender.send(ADDRESS, "Bill", "Body", "Body", ""));
        server.verify();
    }

    @Test
    void invoiceSkipsBlankEmailAndSurfacesTransportTimeoutForRetry() {
        var adapter = new BrevoNewInvoiceEmailChannelAdapter(builder.build(), settings, mock(AuthProperties.class));
        server.expect(requestTo(ENDPOINT)).andExpect(jsonPath("$.to[0].email").value(ADDRESS))
            .andRespond(withException(new SocketTimeoutException()));
        server.expect(requestTo(ENDPOINT)).andRespond(withStatus(HttpStatus.CREATED));
        adapter.send(invoice(" "));
        var payload = invoice(ADDRESS);
        assertThrows(ResourceAccessException.class, () -> adapter.send(payload));
        adapter.send(payload);
        server.verify();
    }

    private DeliveryPayload invoice(String email) {
        return new DeliveryPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
            "Customer", email, UUID.randomUUID(), Map.of("total", 1000L));
    }
}
