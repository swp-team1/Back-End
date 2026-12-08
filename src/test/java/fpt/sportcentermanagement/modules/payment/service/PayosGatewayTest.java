package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.modules.payment.config.PayosProperties;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PayosGatewayTest {

    @Test
    void verifiesWebhookSignatureUsingSortedDataFields() throws Exception {
        PayosProperties properties = new PayosProperties();
        properties.setChecksumKey("test-checksum-key");
        PayosGateway gateway = new PayosGateway(properties);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reference", "bank-123");
        data.put("amount", 120000);
        data.put("orderCode", 17);
        String signature = signature(
                "amount=120000&orderCode=17&reference=bank-123",
                "test-checksum-key"
        );

        assertThat(gateway.verifyWebhook(data, signature)).isTrue();
        data.put("amount", 120001);
        assertThat(gateway.verifyWebhook(data, signature)).isFalse();
    }

    @Test
    void rejectsMalformedSignaturesAndUnconfiguredChecksumKeys() {
        PayosProperties properties = new PayosProperties();
        PayosGateway gateway = new PayosGateway(properties);

        assertThat(gateway.verifyWebhook(Map.of("orderCode", 1), "not-hex")).isFalse();

        properties.setChecksumKey("configured");
        assertThat(gateway.verifyWebhook(Map.of("orderCode", 1), "not-hex")).isFalse();
    }

    private String signature(String canonicalData, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(canonicalData.getBytes(StandardCharsets.UTF_8)));
    }
}
