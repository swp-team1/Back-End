package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.modules.payment.config.PayosProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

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

    @Test
    void createCheckoutSendsExpiredAtUnixTimestamp() {
        PayosProperties properties = configuredProperties();
        RestClient.Builder builder = RestClient.builder().baseUrl(properties.getApiBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PayosGateway gateway = new PayosGateway(properties, builder.build());

        Instant expiresAt = Instant.parse("2026-12-10T10:15:30Z");
        server.expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-client-id", "client-id"))
                .andExpect(header("x-api-key", "api-key"))
                .andExpect(jsonPath("$.orderCode").value(42))
                .andExpect(jsonPath("$.amount").value(120000))
                .andExpect(jsonPath("$.expiredAt").value(expiresAt.getEpochSecond()))
                .andRespond(withSuccess(
                        """
                        {"code":"00","desc":"success","data":{"orderCode":42,"amount":120000,"paymentLinkId":"link-42","checkoutUrl":"https://pay.payos.vn/web/link-42"}}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        PayosGateway.CheckoutLink result = gateway.createCheckout(
                42L,
                new BigDecimal("120000.00"),
                "Goi Tap Thang",
                expiresAt
        );

        assertThat(result.paymentLinkId()).isEqualTo("link-42");
        assertThat(result.checkoutUrl()).isEqualTo("https://pay.payos.vn/web/link-42");
        server.verify();
    }

    @Test
    void cancelPaymentSyncsWithPayosAndDetectsAlreadyPaidOrClosed() {
        PayosProperties properties = configuredProperties();
        RestClient.Builder builder = RestClient.builder().baseUrl(properties.getApiBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PayosGateway gateway = new PayosGateway(properties, builder.build());

        server.expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/42/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.cancellationReason", containsString("Cancelled")))
                .andRespond(withSuccess(
                        """
                        {"code":"00","desc":"success","data":{"orderCode":42,"status":"CANCELLED"}}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        server.expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/43/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        """
                        {"code":"231","desc":"Payment link already paid","data":{"orderCode":43,"status":"PAID"}}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        server.expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/44/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withResourceNotFound());
        server.expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/44"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withResourceNotFound());

        assertThat(gateway.cancelPayment(42L, "Cancelled")).isEqualTo(PayosGateway.CancelOutcome.CANCELLED);
        assertThat(gateway.cancelPayment(43L, "Payment expired")).isEqualTo(PayosGateway.CancelOutcome.ALREADY_PAID);
        assertThat(gateway.cancelPayment(44L, "Payment expired")).isEqualTo(PayosGateway.CancelOutcome.ALREADY_CLOSED);
        server.verify();

        PayosGateway unconfigured = new PayosGateway(new PayosProperties());
        assertThat(unconfigured.cancelPayment(42L, "Cancelled"))
                .isEqualTo(PayosGateway.CancelOutcome.SKIPPED_UNCONFIGURED);
    }

    @Test
    void doesNotAssumeLinkClosedWhenCancelIsNotFoundButLookupFindsPendingLink() {
        PayosProperties properties = configuredProperties();
        RestClient.Builder builder = RestClient.builder().baseUrl(properties.getApiBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PayosGateway gateway = new PayosGateway(properties, builder.build());

        server.expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/45/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withResourceNotFound());
        server.expect(requestTo("https://api-merchant.payos.vn/v2/payment-requests/45"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        """
                        {"code":"00","data":{"orderCode":45,"amount":120000,"id":"link-45","status":"PENDING","checkoutUrl":"https://pay.payos.vn/web/link-45"}}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> gateway.cancelPayment(45L, "Payment expired"))
                .isInstanceOf(fpt.sportcentermanagement.common.exception.BusinessException.class)
                .hasMessageContaining("cancel request failed");
        server.verify();
    }

    private PayosProperties configuredProperties() {
        PayosProperties properties = new PayosProperties();
        properties.setApiBaseUrl("https://api-merchant.payos.vn");
        properties.setClientId("client-id");
        properties.setApiKey("api-key");
        properties.setChecksumKey("test-checksum-key");
        properties.setReturnUrl("http://localhost:3000/return");
        properties.setCancelUrl("http://localhost:3000/cancel");
        return properties;
    }

    private String signature(String canonicalData, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(canonicalData.getBytes(StandardCharsets.UTF_8)));
    }
}
