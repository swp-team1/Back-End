package fpt.sportcentermanagement.modules.payment.vnpay;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

/**
 * Builds signed VNPAY 2.1.0 checkout URLs and verifies HMAC-SHA512 IPN/return signatures.
 */
@Service
public class VnpayService {

    private static final DateTimeFormatter VNPAY_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final ZoneId VNPAY_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final VnpayProperties properties;

    public VnpayService(VnpayProperties properties) {
        this.properties = properties;
    }

    public int expireMinutes() {
        return properties.expireMinutes() > 0 ? properties.expireMinutes() : 15;
    }

    public boolean isConfigured() {
        return properties.tmnCode() != null && !properties.tmnCode().isBlank()
                && properties.hashSecret() != null && !properties.hashSecret().isBlank()
                && properties.payUrl() != null && !properties.payUrl().isBlank()
                && properties.returnUrl() != null && !properties.returnUrl().isBlank();
    }

    public String buildPaymentUrl(Payment payment, String orderInfo, String clientIp) {
        if (!isConfigured()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "VNPAY payment gateway is not configured");
        }

        ZonedDateTime now = ZonedDateTime.now(VNPAY_ZONE);
        int expireMinutes = properties.expireMinutes() > 0 ? properties.expireMinutes() : 15;
        long amountVndTimes100 = payment.getAmount().multiply(BigDecimal.valueOf(100)).longValueExact();

        TreeMap<String, String> params = new TreeMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", properties.tmnCode().trim());
        params.put("vnp_Amount", String.valueOf(amountVndTimes100));
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", payment.getTransactionReference());
        params.put("vnp_OrderInfo", orderInfo);
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", properties.returnUrl().trim());
        params.put("vnp_IpAddr", sanitizeIp(clientIp));
        params.put("vnp_CreateDate", VNPAY_DATE_FORMAT.format(now));
        params.put("vnp_ExpireDate", VNPAY_DATE_FORMAT.format(now.plusMinutes(expireMinutes)));

        String encodedQuery = buildEncodedQueryString(params);
        String secureHash = hmacSha512(properties.hashSecret().trim(), encodedQuery);
        return properties.payUrl().trim() + "?" + encodedQuery + "&vnp_SecureHash=" + secureHash;
    }

    public boolean verifySignature(Map<String, String> params) {
        if (!isConfigured() || params == null || params.isEmpty()) {
            return false;
        }
        String receivedHash = params.get("vnp_SecureHash");
        if (receivedHash == null || receivedHash.isBlank()) {
            return false;
        }

        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || value == null || value.isBlank()) {
                continue;
            }
            if ("vnp_SecureHash".equals(key) || "vnp_SecureHashType".equals(key)) {
                continue;
            }
            sorted.put(key, value);
        }

        String hashData = buildEncodedQueryString(sorted);
        String expectedHash = hmacSha512(properties.hashSecret().trim(), hashData);
        return MessageDigest.isEqual(
                expectedHash.toLowerCase().getBytes(StandardCharsets.UTF_8),
                receivedHash.trim().toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }

    public String hmacSha512(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
            mac.init(keySpec);
            byte[] rawHmac = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(rawHmac);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute VNPAY HMAC-SHA512", ex);
        }
    }

    private String buildEncodedQueryString(TreeMap<String, String> sortedParams) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : sortedParams.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.US_ASCII))
                    .append('=')
                    .append(URLEncoder.encode(entry.getValue(), StandardCharsets.US_ASCII));
        }
        return sb.toString();
    }

    private String sanitizeIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank() || clientIp.contains(":")) {
            return "127.0.0.1";
        }
        String firstIp = clientIp.split(",")[0].trim();
        return firstIp.isEmpty() ? "127.0.0.1" : firstIp;
    }
}
