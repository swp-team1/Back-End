package fpt.sportcentermanagement.api;

import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.invoice.repository.InvoiceRepository;
import fpt.sportcentermanagement.modules.notification.repository.NotificationRepository;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("pgtest")
@EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/sports_center_test(?:\\?.*)?"
)
class PaymentApiPostgresTest extends PostgresApiTestSupport {

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private MemberSubscriptionRepository subscriptionRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    void offlinePaymentIsIdempotentIssuesInvoiceUpdatesSubscriptionAndNotifiesMember() throws Exception {
        String memberEmail = uniqueEmail("billing-member");
        registerMember(memberEmail);
        verifyUserEmail(memberEmail);
        String memberToken = login(memberEmail, PASSWORD);
        var manager = createUser(UserRole.MANAGER, uniqueEmail("billing-manager"));
        String managerToken = login(manager.getEmail(), PASSWORD);
        var receptionist = createUser(UserRole.RECEPTIONIST, uniqueEmail("billing-receptionist"));
        String receptionistToken = login(receptionist.getEmail(), PASSWORD);
        var membershipPackage = createPackage();

        JsonNode pendingSubscription = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions",
                memberToken,
                Map.of("membershipPackageId", membershipPackage.getId()),
                201
        ).path("data");
        long subscriptionId = pendingSubscription.path("id").asLong();
        assertThat(pendingSubscription.path("status").asText()).isEqualTo("PENDING_PAYMENT");

        Map<String, Object> paymentRequest = Map.of(
                "subscriptionId", subscriptionId,
                "paymentMethod", "CASH",
                "idempotencyKey", "offline-" + java.util.UUID.randomUUID()
        );
        // BR29: Manager is forbidden from recording counter/offline payments
        exchange(
                HttpMethod.POST,
                "/api/v1/payments/offline",
                managerToken,
                paymentRequest,
                403
        );
        JsonNode payment = exchange(
                HttpMethod.POST,
                "/api/v1/payments/offline",
                receptionistToken,
                paymentRequest,
                201
        ).path("data");
        long paymentId = payment.path("id").asLong();
        assertThat(payment.path("status").asText()).isEqualTo(PaymentStatus.PAID.name());

        JsonNode replay = exchange(
                HttpMethod.POST,
                "/api/v1/payments/offline",
                receptionistToken,
                paymentRequest,
                201
        ).path("data");
        assertThat(replay.path("id").asLong()).isEqualTo(paymentId);
        assertThat(paymentRepository.findByIdempotencyKey((String) paymentRequest.get("idempotencyKey")))
                .isPresent();
        assertThat(invoiceRepository.findByPaymentId(paymentId)).isPresent();
        assertThat(invoiceRepository.findByPaymentId(paymentId).orElseThrow().getInvoiceNumber())
                .isEqualTo("INV-" + String.format("%012d", paymentId));
        assertThat(subscriptionRepository.findById(subscriptionId).orElseThrow().getStatus())
                .isEqualTo(fpt.sportcentermanagement.common.enums.SubscriptionStatus.ACTIVE);

        JsonNode invoices = exchange(
                HttpMethod.GET,
                "/api/v1/invoices/me",
                memberToken,
                null,
                200
        ).path("data");
        assertThat(invoices.isArray()).isTrue();
        assertThat(invoices.size()).isEqualTo(1);

        JsonNode notifications = exchange(
                HttpMethod.GET,
                "/api/v1/notifications/me?unreadOnly=true",
                memberToken,
                null,
                200
        ).path("data");
        assertThat(notifications.toString()).contains("PAYMENT_CONFIRMED");

        JsonNode memberPaymentList = exchange(
                HttpMethod.GET,
                "/api/v1/payments/me",
                memberToken,
                null,
                200
        ).path("data");
        assertThat(memberPaymentList.size()).isEqualTo(1);
        assertThat(notificationRepository.countByRecipientIdAndIsReadFalse(
                userRepository.findByEmailIgnoreCase(memberEmail).orElseThrow().getId()
        )).isEqualTo(1);

        assertSupportRequestWorkflow(memberToken, managerToken);

        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        JsonNode report = exchange(
                HttpMethod.GET,
                "/api/v1/reports/revenue?startDate=" + today + "&endDate=" + today,
                managerToken,
                null,
                200
        ).path("data");
        assertThat(report.path("paidTransactions").asLong()).isEqualTo(1);
        assertThat(report.path("paidRevenue").decimalValue())
                .isEqualByComparingTo(membershipPackage.getPrice());

        exchange(
                HttpMethod.GET,
                "/api/v1/reports/revenue?startDate=" + today + "&endDate=" + today,
                memberToken,
                null,
                403
        );
    }

    @Test
    void sepayOnlineCheckoutAndWebhookActivatesSubscriptionAndIssuesInvoice() throws Exception {
        String memberEmail = uniqueEmail("sepay-member");
        registerMember(memberEmail);
        verifyUserEmail(memberEmail);
        String memberToken = login(memberEmail, PASSWORD);
        var membershipPackage = createPackage();

        JsonNode pendingSub = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions",
                memberToken,
                Map.of("membershipPackageId", membershipPackage.getId()),
                201
        ).path("data");
        long subscriptionId = pendingSub.path("id").asLong();

        JsonNode checkout = exchange(
                HttpMethod.POST,
                "/api/v1/payments/online/checkout",
                memberToken,
                Map.of("subscriptionId", subscriptionId, "idempotencyKey", "sepay-" + java.util.UUID.randomUUID()),
                201
        ).path("data");
        long paymentId = checkout.path("id").asLong();
        String expectedCode = "DH" + paymentId;
        assertThat(checkout.path("provider").asText()).isEqualTo("SEPAY");
        assertThat(checkout.path("status").asText()).isEqualTo(PaymentStatus.PENDING.name());
        assertThat(checkout.path("transactionReference").asText()).isEqualTo(expectedCode);
        assertThat(checkout.path("checkoutUrl").asText()).contains("qr.sepay.vn/img").contains("des=" + expectedCode);

        Map<String, Object> webhookPayload = Map.of(
                "id", 77001,
                "gateway", "MBBank",
                "accountNumber", "0123456789",
                "code", expectedCode,
                "content", "Thanh toan " + expectedCode,
                "transferType", "in",
                "transferAmount", membershipPackage.getPrice(),
                "referenceCode", "FT-SEPAY-" + paymentId
        );

        exchangeWithAuthHeader(
                HttpMethod.POST,
                "/api/sepay/webhook",
                "Apikey wrong-key",
                webhookPayload,
                401
        );

        JsonNode webhookResponse = exchangeWithAuthHeader(
                HttpMethod.POST,
                "/api/sepay/webhook",
                "Apikey pgtest-sepay-webhook-key",
                webhookPayload,
                200
        );
        assertThat(webhookResponse.path("success").asBoolean()).isTrue();

        assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(subscriptionRepository.findById(subscriptionId).orElseThrow().getStatus())
                .isEqualTo(fpt.sportcentermanagement.common.enums.SubscriptionStatus.ACTIVE);
        assertThat(invoiceRepository.findByPaymentId(paymentId)).isPresent();
    }

    @Test
    void memberCanCancelPendingSubscriptionWithPendingSepayPaymentAndPurchaseAnother() throws Exception {
        String memberEmail = uniqueEmail("cancel-sub-member");
        registerMember(memberEmail);
        verifyUserEmail(memberEmail);
        String memberToken = login(memberEmail, PASSWORD);
        var pkg1 = createPackage();
        var pkg2 = createPackage();

        long firstSubId = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions",
                memberToken,
                Map.of("membershipPackageId", pkg1.getId()),
                201
        ).path("data").path("id").asLong();

        long pendingPaymentId = exchange(
                HttpMethod.POST,
                "/api/v1/payments/online/checkout",
                memberToken,
                Map.of("subscriptionId", firstSubId, "idempotencyKey", "cancel-sub-" + java.util.UUID.randomUUID()),
                201
        ).path("data").path("id").asLong();

        JsonNode cancelledSub = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions/" + firstSubId + "/cancel",
                memberToken,
                null,
                200
        ).path("data");
        assertThat(cancelledSub.path("status").asText()).isEqualTo("CANCELLED");
        assertThat(paymentRepository.findById(pendingPaymentId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.FAILED);

        JsonNode secondSub = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions",
                memberToken,
                Map.of("membershipPackageId", pkg2.getId()),
                201
        ).path("data");
        assertThat(secondSub.path("status").asText()).isEqualTo("PENDING_PAYMENT");
        assertThat(secondSub.path("membershipPackageId").asLong()).isEqualTo(pkg2.getId());
    }

    @Test
    void sepayWebhookEdgeCasesWrongAmountReplayAndLateWebhookReconciliation() throws Exception {
        String memberEmail = uniqueEmail("sepay-edge-member");
        registerMember(memberEmail);
        verifyUserEmail(memberEmail);
        String memberToken = login(memberEmail, PASSWORD);
        var receptionist = createUser(UserRole.RECEPTIONIST, uniqueEmail("sepay-edge-recep"));
        String receptionistToken = login(receptionist.getEmail(), PASSWORD);
        var pkg = createPackage();

        long subId = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions",
                memberToken,
                Map.of("membershipPackageId", pkg.getId()),
                201
        ).path("data").path("id").asLong();

        long payment1Id = exchange(
                HttpMethod.POST,
                "/api/v1/payments/online/checkout",
                memberToken,
                Map.of("subscriptionId", subId, "idempotencyKey", "edge-p1-" + java.util.UUID.randomUUID()),
                201
        ).path("data").path("id").asLong();

        // 1. Wrong amount via /api/v1/payments/sepay/webhook -> 409, remains PENDING
        exchangeWithAuthHeader(
                HttpMethod.POST,
                "/api/v1/payments/sepay/webhook",
                "Apikey pgtest-sepay-webhook-key",
                Map.of(
                        "id", 88001,
                        "code", "DH" + payment1Id,
                        "content", "Thanh toan DH" + payment1Id,
                        "transferType", "in",
                        "transferAmount", 1000,
                        "referenceCode", "FT-WRONG-" + payment1Id
                ),
                409
        );
        assertThat(paymentRepository.findById(payment1Id).orElseThrow().getStatus()).isEqualTo(PaymentStatus.PENDING);

        // 2. Member cancels payment1, then late webhook arrives on /api/v1/sepay/webhook -> RECONCILIATION_REQUIRED
        exchange(
                HttpMethod.POST,
                "/api/v1/payments/" + payment1Id + "/cancel",
                memberToken,
                Map.of("reason", "Changed mind"),
                200
        );
        assertThat(paymentRepository.findById(payment1Id).orElseThrow().getStatus()).isEqualTo(PaymentStatus.FAILED);

        JsonNode lateRes = exchangeWithAuthHeader(
                HttpMethod.POST,
                "/api/v1/sepay/webhook",
                "Apikey pgtest-sepay-webhook-key",
                Map.of(
                        "id", 88002,
                        "code", "DH" + payment1Id,
                        "content", "Thanh toan DH" + payment1Id,
                        "transferType", "in",
                        "transferAmount", pkg.getPrice(),
                        "referenceCode", "FT-LATE-" + payment1Id
                ),
                200
        );
        assertThat(lateRes.path("success").asBoolean()).isTrue();
        assertThat(paymentRepository.findById(payment1Id).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.RECONCILIATION_REQUIRED);
        assertThat(invoiceRepository.findByPaymentId(payment1Id)).isEmpty();

        // 3. Offline payment and subscription cancel are both blocked while RECONCILIATION_REQUIRED exists
        exchange(
                HttpMethod.POST,
                "/api/v1/payments/offline",
                receptionistToken,
                Map.of(
                        "subscriptionId", subId,
                        "paymentMethod", "CASH",
                        "idempotencyKey", "edge-off-" + java.util.UUID.randomUUID()
                ),
                409
        );
        exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions/" + subId + "/cancel",
                memberToken,
                null,
                409
        );
    }

    private void assertSupportRequestWorkflow(String memberToken, String managerToken) throws Exception {
        JsonNode created = exchange(
                HttpMethod.POST,
                "/api/v1/support-requests",
                memberToken,
                Map.of("subject", "Membership question", "description", "Please explain my membership."),
                201
        ).path("data");
        long requestId = created.path("id").asLong();
        assertThat(created.path("status").asText()).isEqualTo(SupportRequestStatus.OPEN.name());

        exchange(
                HttpMethod.PATCH,
                "/api/v1/support-requests/" + requestId + "/status",
                managerToken,
                Map.of("status", "IN_PROGRESS"),
                200
        );
        JsonNode resolved = exchange(
                HttpMethod.PATCH,
                "/api/v1/support-requests/" + requestId + "/status",
                managerToken,
                Map.of("status", "RESOLVED", "resolution", "Membership details sent."),
                200
        ).path("data");
        assertThat(resolved.path("status").asText()).isEqualTo(SupportRequestStatus.RESOLVED.name());

        JsonNode memberRequests = exchange(
                HttpMethod.GET,
                "/api/v1/support-requests/me",
                memberToken,
                null,
                200
        ).path("data");
        assertThat(memberRequests.size()).isEqualTo(1);
        assertThat(memberRequests.get(0).path("resolution").asText()).isEqualTo("Membership details sent.");
    }
}
