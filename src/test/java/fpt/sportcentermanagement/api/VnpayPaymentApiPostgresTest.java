package fpt.sportcentermanagement.api;

import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.invoice.repository.InvoiceRepository;
import fpt.sportcentermanagement.modules.payment.vnpay.VnpayProperties;
import fpt.sportcentermanagement.modules.payment.vnpay.VnpayService;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("pgtest")
@EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/sports_center_test(?:\\?.*)?"
)
class VnpayPaymentApiPostgresTest extends PostgresApiTestSupport {

    @Autowired private MemberSubscriptionRepository subscriptionRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private VnpayService vnpayService;
    @Autowired private VnpayProperties vnpayProperties;

    @Test
    void memberChecksOutWithVnpayAndIpnActivatesSubscriptionAndIssuesInvoice() throws Exception {
        User member = createUser(UserRole.MEMBER, uniqueEmail("vnpay-member"));
        String memberToken = login(member.getEmail(), PASSWORD);
        var pkg = createPackage();

        JsonNode sub = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions",
                memberToken,
                Map.of("membershipPackageId", pkg.getId()),
                201
        ).path("data");
        long subscriptionId = sub.path("id").asLong();

        JsonNode checkout1 = exchange(
                HttpMethod.POST,
                "/api/v1/payments/vnpay/checkout",
                memberToken,
                Map.of("subscriptionId", subscriptionId, "idempotencyKey", "vnpay-idem-1"),
                201
        ).path("data");
        long paymentId = checkout1.path("id").asLong();
        String txRef = checkout1.path("transactionReference").asText();
        assertThat(checkout1.path("checkoutUrl").asText()).startsWith("https://sandbox.vnpaytest.vn/paymentv2/vpcpay.html?");

        // Idempotent replay
        JsonNode checkout2 = exchange(
                HttpMethod.POST,
                "/api/v1/payments/vnpay/checkout",
                memberToken,
                Map.of("subscriptionId", subscriptionId, "idempotencyKey", "vnpay-idem-1"),
                201
        ).path("data");
        assertThat(checkout2.path("id").asLong()).isEqualTo(paymentId);

        // Invalid checksum -> RspCode 97
        JsonNode invalidIpn = exchange(
                HttpMethod.GET,
                "/api/v1/payments/vnpay/ipn?vnp_TxnRef=" + txRef + "&vnp_Amount=12000000&vnp_ResponseCode=00&vnp_TransactionStatus=00&vnp_SecureHash=bad",
                null,
                null,
                200
        );
        assertThat(invalidIpn.path("RspCode").asText()).isEqualTo("97");

        // Valid signed IPN -> RspCode 00
        TreeMap<String, String> params = new TreeMap<>();
        params.put("vnp_TmnCode", vnpayProperties.tmnCode());
        params.put("vnp_TxnRef", txRef);
        params.put("vnp_Amount", "12000000");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TransactionStatus", "00");
        params.put("vnp_TransactionNo", "14499887");
        String query = buildQuery(params);
        String hash = vnpayService.hmacSha512(vnpayProperties.hashSecret(), query);

        JsonNode okIpn = exchange(
                HttpMethod.GET,
                "/api/v1/payments/vnpay/ipn?" + query + "&vnp_SecureHash=" + hash,
                null,
                null,
                200
        );
        assertThat(okIpn.path("RspCode").asText()).isEqualTo("00");

        // Replay IPN -> RspCode 02
        JsonNode replayIpn = exchange(
                HttpMethod.GET,
                "/api/v1/payments/vnpay/ipn?" + query + "&vnp_SecureHash=" + hash,
                null,
                null,
                200
        );
        assertThat(replayIpn.path("RspCode").asText()).isEqualTo("02");

        assertThat(subscriptionRepository.findById(subscriptionId).orElseThrow().getStatus())
                .isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(invoiceRepository.findByPaymentId(paymentId)).isPresent();

        JsonNode paymentDetail = exchange(
                HttpMethod.GET,
                "/api/v1/payments/" + paymentId,
                memberToken,
                null,
                200
        ).path("data");
        assertThat(paymentDetail.path("status").asText()).isEqualTo(PaymentStatus.PAID.name());
    }

    private String buildQuery(TreeMap<String, String> params) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.US_ASCII))
                    .append('=')
                    .append(URLEncoder.encode(entry.getValue(), StandardCharsets.US_ASCII));
        }
        return sb.toString();
    }
}
