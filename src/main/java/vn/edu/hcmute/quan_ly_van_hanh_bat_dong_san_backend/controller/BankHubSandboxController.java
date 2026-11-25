package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.BankHubSandboxStore.Webhook;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BankHubSandbox;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BankHubSandboxService;

import java.time.DateTimeException;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BankHubSandboxService.required;

@RestController
@RequestMapping(BankHubSandbox.ROUTE)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.uc41.bankhub.enabled", havingValue = "true")
public class BankHubSandboxController {
    private static final Set<String> LIFECYCLE = Set.of("BANK_ACCOUNT_LINKED", "BANK_ACCOUNT_UNLINKED",
            "BANK_ACCOUNT_INACTIVATED", "BANK_ACCOUNT_REACTIVATED", "LINK_TOKEN_EXPIRED", "LINK_TOKEN_REVOKED",
            "LINK_SESSION_EXPIRED", "LINK_SESSION_FAILED", "LINK_SESSION_ABANDONED");
    private final BankHubSandbox bank;
    private final BankHubSandboxService service;

    @PostMapping("/webhook")
    public Map<String, Boolean> webhook(@RequestHeader(name = "X-Secret-Key", required = false) String key,
                                        @RequestBody JsonNode body) {
        if (!bank.acceptsWebhook(key)) throw unauthorized();
        if (!"1.0".equals(required(body, "version", 10))) throw FundingFailure.invalid("version", "Phiên bản webhook chưa hỗ trợ.");
        String type = required(body, "event", 50);
        if (!LIFECYCLE.contains(type)) return Map.of("success", true);
        try {
            var metadata = body.path("metadata");
            var time = body.path("timestamp");
            if (!time.isIntegralNumber() || !time.canConvertToLong()) throw new IllegalArgumentException("timestamp");
            String account = type.startsWith("BANK_ACCOUNT_") ? required(metadata, "bank_account_xid", 36) : null;
            String accountType = metadata.path("account_type").asText(null);
            if (accountType != null && !BankHubSandbox.ACCOUNT_TYPES.contains(accountType))
                throw FundingFailure.invalid("account_type", "Loại tài khoản không hợp lệ.");
            service.receive(new Webhook(UUID.fromString(required(body, "xid", 36)), type,
                    UUID.fromString(required(metadata, "link_token_xid", 36)),
                    account == null ? null : UUID.fromString(account), accountType, Instant.ofEpochSecond(time.longValue())));
            return Map.of("success", true);
        } catch (IllegalArgumentException | DateTimeException failure) {
            throw FundingFailure.invalid("body", "Webhook Bank Hub không hợp lệ.");
        }
    }

    @PostMapping("/ipn")
    public Map<String, Boolean> ipn(@RequestHeader(name = "Authorization", required = false) String key,
                                    @RequestBody JsonNode body) {
        if (!bank.acceptsIpn(key)) throw unauthorized();
        try {
            service.ipn(service.transfer(body));
            return Map.of("success", true);
        } catch (IllegalArgumentException failure) {
            throw FundingFailure.invalid("body", "IPN Bank Hub không hợp lệ.");
        }
    }

    private static FundingFailure unauthorized() {
        return new FundingFailure(HttpStatus.UNAUTHORIZED, "UC41_INVALID_EVENT", "Không xác minh được sự kiện Bank Hub.");
    }
}
