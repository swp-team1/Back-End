package fpt.sportcentermanagement.api;

import fpt.sportcentermanagement.common.enums.PaymentProvider;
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
import java.util.UUID;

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
        assertThat(checkout1.path("provider").asText()).isEqualTo(PaymentProvider.VNPAY.name());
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
        assertThat(checkout2.path("provider").asText()).isEqualTo(PaymentProvider.VNPAY.name());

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
        String signedQuery = signedIpnQuery(txRef);
        JsonNode okIpn = exchange(
                HttpMethod.GET,
                "/api/v1/payments/vnpay/ipn?" + signedQuery,
                null,
                null,
                200
        );
        assertThat(okIpn.path("RspCode").asText()).isEqualTo("00");

        // Replay IPN -> RspCode 02
        JsonNode replayIpn = exchange(
                HttpMethod.GET,
                "/api/v1/payments/vnpay/ipn?" + signedQuery,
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
        assertThat(paymentDetail.path("provider").asText()).isEqualTo(PaymentProvider.VNPAY.name());
    }

    @Test
    void rejectsDoublePaymentAcrossChannelsAndReconcilesLateIpnAfterGatewayFailureAndOfflinePayment() throws Exception {
        User member = createUser(UserRole.MEMBER, uniqueEmail("vnpay-late-member"));
        User receptionist = createUser(UserRole.RECEPTIONIST, uniqueEmail("vnpay-late-recep"));
        String memberToken = login(member.getEmail(), PASSWORD);
        String recepToken = login(receptionist.getEmail(), PASSWORD);
        var pkg = createPackage();

        long subscriptionId = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions",
                memberToken,
                Map.of("membershipPackageId", pkg.getId()),
                201
        ).path("data").path("id").asLong();

        // 1. Start VNPAY checkout
        JsonNode vnpayCheckout = exchange(
                HttpMethod.POST,
                "/api/v1/payments/vnpay/checkout",
                memberToken,
                Map.of("subscriptionId", subscriptionId, "idempotencyKey", "vnp-first-" + UUID.randomUUID()),
                201
        ).path("data");
        long vnpayPaymentId = vnpayCheckout.path("id").asLong();
        String txRef = vnpayCheckout.path("transactionReference").asText();

        // 2. Concurrent/second attempt at counter while VNPAY is PENDING must fail with 409
        exchange(
                HttpMethod.POST,
                "/api/v1/payments/offline",
                recepToken,
                Map.of(
                        "subscriptionId", subscriptionId,
                        "paymentMethod", "CASH",
                        "idempotencyKey", "offline-conflict-" + UUID.randomUUID()
                ),
                409
        );

        // VNPAY cannot be cancelled locally; wait for its signed failure callback before cash payment.
        exchange(
                HttpMethod.POST,
                "/api/v1/payments/" + vnpayPaymentId + "/cancel",
                memberToken,
                Map.of("reason", "Paying at counter"),
                409
        );
        JsonNode failedIpn = exchange(
                HttpMethod.GET,
                "/api/v1/payments/vnpay/ipn?" + signedIpnQuery(txRef, "24", "02"),
                null,
                null,
                200
        );
        assertThat(failedIpn.path("RspCode").asText()).isEqualTo("00");
        JsonNode failedDetail = exchange(
                HttpMethod.GET,
                "/api/v1/payments/" + vnpayPaymentId,
                memberToken,
                null,
                200
        ).path("data");
        assertThat(failedDetail.path("status").asText()).isEqualTo("FAILED");

        // A failed gateway payment releases the subscription for offline settlement.
        JsonNode cashPayment = exchange(
                HttpMethod.POST,
                "/api/v1/payments/offline",
                recepToken,
                Map.of(
                        "subscriptionId", subscriptionId,
                        "paymentMethod", "CASH",
                        "idempotencyKey", "offline-settled-" + UUID.randomUUID()
                ),
                201
        ).path("data");
        long cashPaymentId = cashPayment.path("id").asLong();
        assertThat(cashPayment.path("status").asText()).isEqualTo("PAID");
        assertThat(cashPayment.path("provider").isNull()).isTrue();

        // A late success callback after cash settlement must be reconciled, never marked PAID or invoiced twice.
        String signedLateQuery = signedIpnQuery(txRef);
        JsonNode lateIpn = exchange(
                HttpMethod.GET,
                "/api/v1/payments/vnpay/ipn?" + signedLateQuery,
                null,
                null,
                200
        );
        assertThat(lateIpn.path("RspCode").asText()).isEqualTo("02");

        JsonNode cancelledDetail = exchange(
                HttpMethod.GET,
                "/api/v1/payments/" + vnpayPaymentId,
                memberToken,
                null,
                200
        ).path("data");
        assertThat(cancelledDetail.path("status").asText()).isEqualTo("RECONCILIATION_REQUIRED");
        assertThat(cancelledDetail.path("failureReason").asText()).contains("Late VNPAY confirmation");
        assertThat(invoiceRepository.findByPaymentId(vnpayPaymentId)).isEmpty();
        assertThat(invoiceRepository.findByPaymentId(cashPaymentId)).isPresent();
    }

    private String signedIpnQuery(String txRef) {
        return signedIpnQuery(txRef, "00", "00");
    }

    private String signedIpnQuery(String txRef, String responseCode, String transactionStatus) {
        TreeMap<String, String> params = new TreeMap<>();
        params.put("vnp_TmnCode", vnpayProperties.tmnCode());
        params.put("vnp_TxnRef", txRef);
        params.put("vnp_Amount", "12000000");
        params.put("vnp_ResponseCode", responseCode);
        params.put("vnp_TransactionStatus", transactionStatus);
        params.put("vnp_TransactionNo", "14499887");
        String query = buildQuery(params);
        String hash = vnpayService.hmacSha512(vnpayProperties.hashSecret(), query);
        return query + "&vnp_SecureHash=" + hash;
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
