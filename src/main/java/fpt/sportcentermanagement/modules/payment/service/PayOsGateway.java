package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.BadRequestException;
import fpt.sportcentermanagement.modules.payment.dto.PayOsCheckoutLink;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@Service
public class PayOsGateway {

    private static final Logger LOGGER = LoggerFactory.getLogger(PayOsGateway.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String clientId;
    private final String apiKey;
    private final String checksumKey;
    private final String returnUrl;
    private final String cancelUrl;

    public PayOsGateway(
            ObjectMapper objectMapper,
            @Value("${app.payos.api-base-url:https://api-merchant.payos.vn}") String apiBaseUrl,
            @Value("${app.payos.client-id:}") String clientId,
            @Value("${app.payos.api-key:}") String apiKey,
            @Value("${app.payos.checksum-key:}") String checksumKey,
            @Value("${app.payos.return-url:}") String returnUrl,
            @Value("${app.payos.cancel-url:}") String cancelUrl) {
        this.restClient = RestClient.builder().baseUrl(apiBaseUrl).build();
        this.objectMapper = objectMapper;
        this.clientId = clientId;
        this.apiKey = apiKey;
        this.checksumKey = checksumKey;
        this.returnUrl = returnUrl;
        this.cancelUrl = cancelUrl;
    }

    public PayOsCheckoutLink createPaymentLink(long orderCode, int amount) {
        validateCredentials();
        if (returnUrl.isBlank() || cancelUrl.isBlank()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PayOS return and cancel URLs are required");
        }
        String description = "SC" + Long.toString(orderCode, 36).toUpperCase();
        String signatureData = "amount=" + amount
                + "&cancelUrl=" + cancelUrl
                + "&description=" + description
                + "&orderCode=" + orderCode
                + "&returnUrl=" + returnUrl;
        String signature = hmacSha256(signatureData);

        Map<String, Object> response;
        try {
            response = restClient.post()
                    .uri("/v2/payment-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("x-client-id", clientId)
                    .header("x-api-key", apiKey)
                    .body(Map.of(
                            "orderCode", orderCode,
                            "amount", amount,
                            "description", description,
                            "cancelUrl", cancelUrl,
                            "returnUrl", returnUrl,
                            "signature", signature
                    ))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
        } catch (RestClientException exception) {
            LOGGER.warn("PayOS payment-link creation failed", exception);
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS payment-link creation failed");
        }

        Map<?, ?> data = getResponseData(response);
        if (data == null || !Long.valueOf(orderCode).equals(readOrderCode(data.get("orderCode")))
                || !isSuccessResponse(response)) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS did not return a valid checkout link");
        }
        String checkoutUrl = responseString(data.get("checkoutUrl"));
        String paymentLinkId = responseString(data.get("paymentLinkId"));
        if (checkoutUrl == null || paymentLinkId == null) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS did not return a valid checkout link");
        }
        return new PayOsCheckoutLink(paymentLinkId, checkoutUrl);
    }

    public void cancelPaymentLink(long orderCode, String reason) {
        validateCredentials();
        Map<String, Object> response;
        try {
            response = restClient.post()
                    .uri("/v2/payment-requests/{orderCode}/cancel", orderCode)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("x-client-id", clientId)
                    .header("x-api-key", apiKey)
                    .body(Map.of(
                            "cancellationReason",
                            reason == null || reason.isBlank() ? "Cancelled by customer" : reason.trim()
                    ))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
        } catch (RestClientException exception) {
            LOGGER.warn("PayOS payment-link cancellation failed", exception);
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS payment-link cancellation failed");
        }

        Map<?, ?> data = getResponseData(response);
        if (data == null || !isSuccessResponse(response)
                || !"CANCELLED".equals(responseString(data.get("status")))) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS could not cancel this payment link");
        }
    }

    public boolean verifyWebhookSignature(Map<String, Object> data, String signature) {
        if (checksumKey.isBlank()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PayOS checksum key is not configured");
        }
        if (data == null || signature == null || !signature.matches("(?i)[0-9a-f]{64}")) {
            return false;
        }
        String expected = hmacSha256(canonicalWebhookData(data));
        byte[] expectedBytes = expected.getBytes(StandardCharsets.US_ASCII);
        byte[] actualBytes = signature.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expectedBytes, actualBytes);
    }

    private String canonicalWebhookData(Map<String, Object> data) {
        TreeMap<String, Object> sortedData = new TreeMap<>(data);
        List<String> fields = new ArrayList<>(sortedData.size());
        sortedData.forEach((key, value) ->
                fields.add(key + "=" + signatureValue(value)));
        return String.join("&", fields);
    }

    private String signatureValue(Object value) {
        if (value == null || "undefined".equals(value) || "null".equals(value)) {
            return "";
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        try {
            return objectMapper.writeValueAsString(sortNestedMaps(value));
        } catch (JacksonException exception) {
            throw new BadRequestException("PayOS webhook data cannot be normalized");
        }
    }

    private Object sortNestedMaps(Object value) {
        if (value instanceof Map<?, ?> map) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            map.forEach((key, nestedValue) -> sorted.put(String.valueOf(key), sortNestedMaps(nestedValue)));
            return sorted;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(this::sortNestedMaps).toList();
        }
        return value;
    }

    private Map<?, ?> getResponseData(Map<String, Object> response) {
        if (response == null || !(response.get("data") instanceof Map<?, ?> data)) {
            return null;
        }
        return data;
    }

    private boolean isSuccessResponse(Map<String, Object> response) {
        return response != null && "00".equals(responseString(response.get("code")));
    }

    private String responseString(Object value) {
        return value instanceof String text ? text : null;
    }

    private Long readOrderCode(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return new java.math.BigDecimal(value.toString()).longValueExact();
        } catch (NumberFormatException | ArithmeticException exception) {
            return null;
        }
    }

    private String hmacSha256(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(checksumKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", exception);
        }
    }

    private void validateCredentials() {
        if (clientId.isBlank() || apiKey.isBlank() || checksumKey.isBlank()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PayOS configuration is incomplete");
        }
    }
}
