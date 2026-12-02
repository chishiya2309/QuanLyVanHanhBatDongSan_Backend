package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.ReceiptOcrProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OcrStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ReceiptOcrService;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
@ConditionalOnProperty(name = "app.ocr.enabled", havingValue = "true")
@Slf4j
public class VisionReceiptOcrServiceImpl implements ReceiptOcrService {

    private static final String PROMPT = """
            Extract Vietnamese bank transfer receipt details from this image.
            Return ONLY valid JSON with these exact keys:
            {
              "readable": boolean,
              "extractedAmount": integer or null (VND amount without separators),
              "referenceCode": string or null (bank transaction / FT reference code),
              "receiverAccount": string or null (recipient bank account number digits),
              "transferContent": string or null (transfer remark / description),
              "confidence": number between 0 and 1
            }
            """;

    private final ReceiptOcrProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public VisionReceiptOcrServiceImpl(ReceiptOcrProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.timeout())
                .build();
    }

    @Override
    public OcrReceiptResult extract(byte[] imageBytes, String contentType) {
        if (!properties.isVisionConfigured()) {
            log.warn("Vision OCR enabled but API key is missing; degrading to OCR_UNAVAILABLE");
            return OcrReceiptResult.unavailable("MISSING_API_KEY");
        }
        try {
            String endpoint = String.format(
                    "%s/v1beta/models/%s:generateContent?key=%s",
                    properties.baseUrl(), properties.model(), properties.apiKey()
            );

            Map<String, Object> payload = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(
                                    Map.of("text", PROMPT),
                                    Map.of("inline_data", Map.of(
                                            "mime_type", contentType,
                                            "data", Base64.getEncoder().encodeToString(imageBytes)
                                    ))
                            )
                    )),
                    "generationConfig", Map.of(
                            "responseMimeType", "application/json",
                            "temperature", 0.0
                    )
            );

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(properties.timeout())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Vision OCR HTTP {} response", response.statusCode());
                return OcrReceiptResult.unavailable("HTTP_" + response.statusCode());
            }

            return parseGeminiResponse(response.body());
        } catch (Exception ex) {
            log.warn("Vision OCR failed/timed out, degrading gracefully: {}", ex.getMessage());
            return OcrReceiptResult.unavailable(ex.getClass().getSimpleName());
        }
    }

    OcrReceiptResult parseGeminiResponse(String responseBody) {
        JsonNode root = objectMapper.readTree(responseBody);
        String text = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
        if (text.isBlank()) {
            return OcrReceiptResult.unreadable("EMPTY_RESPONSE");
        }

        JsonNode parsed = objectMapper.readTree(text);
        boolean readable = parsed.path("readable").asBoolean(true);
        if (!readable) {
            return OcrReceiptResult.unreadable(text);
        }

        Long amount = parsed.hasNonNull("extractedAmount") ? parsed.get("extractedAmount").asLong() : null;
        String ref = blankToNull(parsed.path("referenceCode").asText(null));
        String account = blankToNull(parsed.path("receiverAccount").asText(null));
        String content = blankToNull(parsed.path("transferContent").asText(null));
        double confidence = parsed.path("confidence").asDouble(0.8);

        if (amount == null && ref == null && account == null && content == null) {
            return OcrReceiptResult.unreadable(text);
        }

        return new OcrReceiptResult(amount, ref, account, content, text, confidence, OcrStatus.SUCCESS);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank() || "null".equalsIgnoreCase(value.strip())) {
            return null;
        }
        return value.strip();
    }
}
