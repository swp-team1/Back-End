package fpt.sportcentermanagement.modules.payment.vnpay;

import fpt.sportcentermanagement.modules.payment.entity.Payment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class VnpayServiceTest {

    private VnpayProperties properties;
    private VnpayService vnpayService;

    @BeforeEach
    void setUp() {
        properties = new VnpayProperties(
                "TESTTMN1",
                "TEST_SECRET_KEY_12345678901234567890",
                "https://sandbox.vnpaytest.vn/paymentv2/vpcpay.html",
                "http://localhost:8080/api/v1/payments/vnpay/return",
                15
        );
        vnpayService = new VnpayService(properties);
    }

    @Test
    void buildsSignedCheckoutUrlAndVerifiesCallbackSignature() {
        Payment payment = new Payment();
        payment.setAmount(new BigDecimal("150000.00"));
        payment.setTransactionReference("VNP1700000000ABC");

        String url = vnpayService.buildPaymentUrl(payment, "Thanh toan goi tap #1", "127.0.0.1");
        assertThat(url).startsWith("https://sandbox.vnpaytest.vn/paymentv2/vpcpay.html?");
        assertThat(url).contains("vnp_TmnCode=TESTTMN1");
        assertThat(url).contains("vnp_Amount=15000000");
        assertThat(url).contains("vnp_TxnRef=VNP1700000000ABC");
        assertThat(url).contains("vnp_SecureHash=");

        Map<String, String> queryParams = parseQuery(URI.create(url).getRawQuery());
        assertThat(vnpayService.verifySignature(queryParams)).isTrue();

        Map<String, String> tampered = new HashMap<>(queryParams);
        tampered.put("vnp_Amount", "100");
        assertThat(vnpayService.verifySignature(tampered)).isFalse();
    }

    private Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> map = new HashMap<>();
        for (String pair : rawQuery.split("&")) {
            String[] kv = pair.split("=", 2);
            String key = URLDecoder.decode(kv[0], StandardCharsets.US_ASCII);
            String value = kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.US_ASCII) : "";
            map.put(key, value);
        }
        return map;
    }
}
