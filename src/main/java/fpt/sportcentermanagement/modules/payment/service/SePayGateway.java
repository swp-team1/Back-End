package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.payment.config.SePayProperties;
import fpt.sportcentermanagement.modules.payment.dto.SePayWebhookRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class SePayGateway {

    private final SePayProperties properties;

    public SePayGateway(SePayProperties properties) {
        this.properties = properties;
    }

    public boolean isConfigured() {
        return !isBlank(properties.getBankCode()) && !isBlank(properties.getAccountNumber());
    }

    public String paymentCodeFor(Long paymentId) {
        return normalizedPrefix() + paymentId;
    }

    public String buildCheckoutQrUrl(Long paymentId, BigDecimal amount) {
        if (!isConfigured()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "SePay is not fully configured");
        }
        long vndAmount = amount.setScale(0, RoundingMode.HALF_UP).longValueExact();
        String baseUrl = isBlank(properties.getQrBaseUrl())
                ? "https://qr.sepay.vn/img"
                : properties.getQrBaseUrl().trim();
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl)
                .queryParam("acc", properties.getAccountNumber().trim())
                .queryParam("bank", properties.getBankCode().trim())
                .queryParam("amount", vndAmount)
                .queryParam("des", paymentCodeFor(paymentId));
        if (!isBlank(properties.getTemplate())) {
            builder.queryParam("template", properties.getTemplate().trim());
        }
        return builder.build().encode().toUriString();
    }

    public boolean verifyWebhook(String authorizationHeader) {
        String configuredKey = properties.getWebhookApiKey();
        if (isBlank(configuredKey)) {
            return properties.isAllowUnsignedWebhook();
        }
        if (isBlank(authorizationHeader)) {
            return false;
        }
        String trimmed = authorizationHeader.trim();
        String prefix = "Apikey ";
        if (trimmed.length() <= prefix.length()
                || !trimmed.regionMatches(true, 0, prefix, 0, prefix.length())) {
            return false;
        }
        String providedKey = trimmed.substring(prefix.length()).trim();
        return MessageDigest.isEqual(
                configuredKey.trim().getBytes(StandardCharsets.UTF_8),
                providedKey.getBytes(StandardCharsets.UTF_8)
        );
    }

    public Optional<Long> extractPaymentId(SePayWebhookRequest request) {
        if (request == null) {
            return Optional.empty();
        }
        Pattern pattern = Pattern.compile(
                "(?i)(?<![A-Z0-9])" + Pattern.quote(normalizedPrefix()) + "(\\d+)(?![A-Z0-9])"
        );
        for (String candidate : new String[]{request.code(), request.content(), request.description()}) {
            if (isBlank(candidate)) {
                continue;
            }
            Matcher matcher = pattern.matcher(candidate);
            if (matcher.find()) {
                try {
                    long parsed = Long.parseLong(matcher.group(1));
                    if (parsed > 0) {
                        return Optional.of(parsed);
                    }
                } catch (NumberFormatException ignored) {
                    return Optional.empty();
                }
            }
        }
        return Optional.empty();
    }

    public String resolveBankReference(SePayWebhookRequest request) {
        if (request == null) {
            return null;
        }
        if (!isBlank(request.referenceCode())) {
            return request.referenceCode().trim();
        }
        if (request.id() != null) {
            return "SEPAY-" + request.id();
        }
        return null;
    }

    private String normalizedPrefix() {
        String raw = properties.getCodePrefix();
        if (isBlank(raw)) {
            return "DH";
        }
        String sanitized = raw.trim().replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        return sanitized.isEmpty() ? "DH" : sanitized;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
