package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.payment.config.PayosProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
public class PayosGateway {

    private final PayosProperties properties;
    private final RestClient restClient;

    @Autowired
    public PayosGateway(PayosProperties properties) {
        this(properties, RestClient.builder()
                .baseUrl(properties.getApiBaseUrl())
                .build());
    }

    PayosGateway(PayosProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    public boolean isConfigured() {
        return !isBlank(properties.getClientId())
                && !isBlank(properties.getApiKey())
                && !isBlank(properties.getChecksumKey())
                && !isBlank(properties.getReturnUrl())
                && !isBlank(properties.getCancelUrl());
    }

    public CheckoutLink createCheckout(
            Long orderCode,
            BigDecimal amount,
            String packageName) {
        return createCheckout(orderCode, amount, packageName, null);
    }

    public CheckoutLink createCheckout(
            Long orderCode,
            BigDecimal amount,
            String packageName,
            Instant expiresAt) {
        ensureConfigured();
        long amountVnd = toVnd(amount);
        String description = "SC" + String.format("%07d", orderCode % 10_000_000);
        String signature = hmacSha256(
                "amount=" + amountVnd
                        + "&cancelUrl=" + properties.getCancelUrl()
                        + "&description=" + description
                        + "&orderCode=" + orderCode
                        + "&returnUrl=" + properties.getReturnUrl(),
                properties.getChecksumKey()
        );
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("orderCode", orderCode);
        body.put("amount", amountVnd);
        body.put("description", description);
        body.put("items", List.of(Map.of(
                "name", packageName,
                "quantity", 1,
                "price", amountVnd
        )));
        body.put("cancelUrl", properties.getCancelUrl());
        body.put("returnUrl", properties.getReturnUrl());
        if (expiresAt != null) {
            body.put("expiredAt", expiresAt.getEpochSecond());
        }
        body.put("signature", signature);

        try {
            var response = restClient.post()
                    .uri("/v2/payment-requests")
                    .header("x-client-id", properties.getClientId())
                    .header("x-api-key", properties.getApiKey())
                    .body(body)
                    .retrieve()
                    .body(PayosCreateResponse.class);
            if (response == null || !"00".equals(response.code())
                    || response.data() == null
                    || response.data().checkoutUrl() == null
                    || response.data().checkoutUrl().isBlank()
                    || response.data().paymentLinkId() == null
                    || response.data().paymentLinkId().isBlank()
                    || response.data().orderCode() == null
                    || response.data().orderCode().longValue() != orderCode.longValue()
                    || response.data().amount() == null
                    || response.data().amount().longValue() != amountVnd) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS returned an invalid checkout response");
            }
            return new CheckoutLink(response.data().paymentLinkId(), response.data().checkoutUrl(), "PENDING");
        } catch (RestClientException ex) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS checkout request failed");
        }
    }

    public Optional<CheckoutLink> findCheckout(Long orderCode, BigDecimal expectedAmount) {
        ensureConfigured();
        try {
            JsonNode response = restClient.get()
                    .uri("/v2/payment-requests/{orderCode}", orderCode)
                    .header("x-client-id", properties.getClientId())
                    .header("x-api-key", properties.getApiKey())
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode data = response == null ? null : response.path("data");
            if (response == null || !"00".equals(response.path("code").asText())
                    || data == null || data.isMissingNode()) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS returned invalid payment-link details");
            }
            Long responseOrderCode = data.path("orderCode").isNumber()
                    ? data.path("orderCode").longValue()
                    : null;
            Long responseAmount = data.path("amount").isNumber()
                    ? data.path("amount").longValue()
                    : null;
            String paymentLinkId = data.path("id").asText();
            String status = data.path("status").asText();
            if (responseOrderCode == null || responseOrderCode.longValue() != orderCode.longValue()
                    || responseAmount == null || responseAmount.longValue() != toVnd(expectedAmount)
                    || paymentLinkId.isBlank() || status.isBlank()) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS payment-link details do not match the order");
            }
            String checkoutUrl = data.path("checkoutUrl").asText();
            if (checkoutUrl.isBlank()) {
                checkoutUrl = "https://pay.payos.vn/web/" + paymentLinkId;
            }
            return Optional.of(new CheckoutLink(paymentLinkId, checkoutUrl, status));
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        } catch (RestClientException ex) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS payment-link lookup failed");
        }
    }

    public boolean isCheckoutClosed(Long orderCode, BigDecimal expectedAmount, String expectedPaymentLinkId) {
        Optional<CheckoutLink> checkout = findCheckout(orderCode, expectedAmount);
        if (checkout.isEmpty()) {
            return false;
        }
        CheckoutLink link = checkout.get();
        if (expectedPaymentLinkId != null && !expectedPaymentLinkId.equals(link.paymentLinkId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS payment-link details do not match the webhook");
        }
        return isTerminalClosedStatus(link.status());
    }

    public CancelOutcome cancelPayment(Long orderCode, String cancellationReason) {
        if (!isConfigured()) {
            return CancelOutcome.SKIPPED_UNCONFIGURED;
        }
        String normalizedReason = cancellationReason != null && !cancellationReason.isBlank()
                ? cancellationReason.trim()
                : "Cancelled";
        try {
            JsonNode response = restClient.post()
                    .uri("/v2/payment-requests/{orderCode}/cancel", orderCode)
                    .header("x-client-id", properties.getClientId())
                    .header("x-api-key", properties.getApiKey())
                    .body(Map.of("cancellationReason", normalizedReason))
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS cancel request returned an empty response");
            }
            String status = response.path("data").path("status").asText("");
            if ("PAID".equalsIgnoreCase(status)) {
                return CancelOutcome.ALREADY_PAID;
            }
            if ("EXPIRED".equalsIgnoreCase(status)) {
                return CancelOutcome.ALREADY_CLOSED;
            }
            if ("CANCELLED".equalsIgnoreCase(status)) {
                return CancelOutcome.CANCELLED;
            }
            return resolveExistingStatusOutcome(orderCode);
        } catch (HttpClientErrorException.NotFound ex) {
            return resolveExistingStatusOutcome(orderCode);
        } catch (HttpClientErrorException ex) {
            return resolveExistingStatusOutcome(orderCode);
        } catch (RestClientException ex) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS cancel request failed");
        }
    }

    private boolean isTerminalClosedStatus(String status) {
        return "CANCELLED".equalsIgnoreCase(status) || "EXPIRED".equalsIgnoreCase(status);
    }

    private CancelOutcome resolveExistingStatusOutcome(Long orderCode) {
        try {
            JsonNode response = restClient.get()
                    .uri("/v2/payment-requests/{orderCode}", orderCode)
                    .header("x-client-id", properties.getClientId())
                    .header("x-api-key", properties.getApiKey())
                    .retrieve()
                    .body(JsonNode.class);
            if (response != null && "00".equals(response.path("code").asText(""))) {
                String status = response.path("data").path("status").asText("");
                if ("PAID".equalsIgnoreCase(status)) {
                    return CancelOutcome.ALREADY_PAID;
                }
                if ("CANCELLED".equalsIgnoreCase(status) || "EXPIRED".equalsIgnoreCase(status)) {
                    return CancelOutcome.ALREADY_CLOSED;
                }
            }
        } catch (HttpClientErrorException.NotFound ex) {
            return CancelOutcome.ALREADY_CLOSED;
        } catch (RestClientException ex) {
            // Fall through to gateway failure below
        }
        throw new BusinessException(HttpStatus.BAD_GATEWAY, "PayOS cancel request failed");
    }

    public boolean verifyWebhook(Map<String, Object> data, String signature) {
        if (data == null || signature == null || signature.isBlank()
                || properties.getChecksumKey() == null || properties.getChecksumKey().isBlank()) {
            return false;
        }
        String canonicalData = data.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + signatureValue(entry.getValue()))
                .collect(java.util.stream.Collectors.joining("&"));
        byte[] expected = HexFormat.of().parseHex(hmacSha256(canonicalData, properties.getChecksumKey()));
        byte[] actual;
        try {
            actual = HexFormat.of().parseHex(signature);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        return MessageDigest.isEqual(expected, actual);
    }

    private void ensureConfigured() {
        if (!isConfigured()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PayOS is not fully configured");
        }
    }

    private long toVnd(BigDecimal amount) {
        try {
            long value = amount.stripTrailingZeros().longValueExact();
            if (value <= 0) {
                throw new ArithmeticException("Amount is outside PayOS VND limits");
            }
            return value;
        } catch (ArithmeticException ex) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "PayOS requires a positive whole-number VND amount within the supported range"
            );
        }
    }

    private String signatureValue(Object value) {
        if (value == null || Objects.equals(value, "undefined") || Objects.equals(value, "null")) {
            return "";
        }
        if (value instanceof Map<?, ?> || value instanceof List<?>) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "PayOS webhook data contains an unsupported value");
        }
        return String.valueOf(value);
    }

    private String hmacSha256(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", ex);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public enum CancelOutcome {
        CANCELLED,
        ALREADY_CLOSED,
        ALREADY_PAID,
        SKIPPED_UNCONFIGURED
    }

    public record CheckoutLink(String paymentLinkId, String checkoutUrl, String status) {
        public CheckoutLink(String paymentLinkId, String checkoutUrl) {
            this(paymentLinkId, checkoutUrl, "PENDING");
        }
    }

    private record PayosCreateResponse(String code, PayosCreateData data) {
    }

    private record PayosCreateData(Long orderCode, Long amount, String paymentLinkId, String checkoutUrl) {
    }
}
