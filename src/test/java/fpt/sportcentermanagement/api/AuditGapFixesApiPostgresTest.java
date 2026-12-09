package fpt.sportcentermanagement.api;

import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("pgtest")
@EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/sports_center_test(?:\\?.*)?"
)
class AuditGapFixesApiPostgresTest extends PostgresApiTestSupport {

    @Autowired
    private MemberSubscriptionRepository subscriptionRepository;

    @Test
    void classFacilityScheduleAndStaffMemberBookingCancelFlowWorksEndToEnd() throws Exception {
        User manager = createUser(UserRole.MANAGER, uniqueEmail("flow2-mgr"));
        User coach = createUser(UserRole.COACH, uniqueEmail("flow2-coach"));
        User receptionist = createUser(UserRole.RECEPTIONIST, uniqueEmail("flow2-recep"));
        User member = createUser(UserRole.MEMBER, uniqueEmail("flow2-member"));

        String managerToken = login(manager.getEmail(), PASSWORD);
        String receptionistToken = login(receptionist.getEmail(), PASSWORD);
        String memberToken = login(member.getEmail(), PASSWORD);

        // 1. Discipline CRUD
        JsonNode disc = exchange(
                HttpMethod.POST, "/api/v1/disciplines", managerToken,
                Map.of("name", "Pilates " + UUID.randomUUID(), "description", "Core training"),
                201
        ).path("data");
        long discId = disc.path("id").asLong();
        exchange(HttpMethod.GET, "/api/v1/disciplines?activeOnly=true", memberToken, null, 200);
        exchange(
                HttpMethod.PUT, "/api/v1/disciplines/" + discId, managerToken,
                Map.of("name", disc.path("name").asText(), "description", "Updated core", "isActive", true),
                200
        );

        // 2. Room CRUD
        JsonNode room = exchange(
                HttpMethod.POST, "/api/v1/rooms", managerToken,
                Map.of("name", "Studio P " + UUID.randomUUID(), "capacity", 12, "description", "Floor 2"),
                201
        ).path("data");
        long roomId = room.path("id").asLong();
        exchange(HttpMethod.GET, "/api/v1/rooms/" + roomId, memberToken, null, 200);

        // 3. SportClass CRUD
        JsonNode sportClass = exchange(
                HttpMethod.POST, "/api/v1/sport-classes", managerToken,
                Map.of("name", "Morning Pilates " + UUID.randomUUID(), "disciplineId", discId, "maxCapacity", 10),
                201
        ).path("data");
        long sportClassId = sportClass.path("id").asLong();

        // 4. ClassSession CRUD + Weekly Schedule + Conflict Detection
        LocalDate nextMonday = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                .plusDays(2)
                .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        JsonNode session = exchange(
                HttpMethod.POST, "/api/v1/class-sessions", managerToken,
                Map.of(
                        "sportClassId", sportClassId,
                        "coachId", coach.getId(),
                        "roomId", roomId,
                        "sessionDate", nextMonday.toString(),
                        "startTime", "09:00:00",
                        "endTime", "10:00:00",
                        "capacity", 8
                ),
                201
        ).path("data");
        long sessionId = session.path("id").asLong();

        // Overlapping session in same room must fail with 409
        exchange(
                HttpMethod.POST, "/api/v1/class-sessions", managerToken,
                Map.of(
                        "sportClassId", sportClassId,
                        "coachId", coach.getId(),
                        "roomId", roomId,
                        "sessionDate", nextMonday.toString(),
                        "startTime", "09:30:00",
                        "endTime", "10:30:00"
                ),
                409
        );

        JsonNode weekly = exchange(
                HttpMethod.GET, "/api/v1/class-sessions/weekly?weekStart=" + nextMonday, memberToken, null, 200
        ).path("data");
        assertThat(weekly.size()).isGreaterThanOrEqualTo(1);

        // 5. Seed active subscription for member
        var pkg = createPackage();
        MemberSubscription sub = new MemberSubscription();
        sub.setMember(member);
        sub.setMembershipPackage(pkg);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setStartDate(LocalDate.now());
        sub.setEndDate(LocalDate.now().plusDays(30));
        sub.setPriceAtPurchase(pkg.getPrice());
        sub.setDurationDaysAtPurchase(30);
        sub.setSessionLimitAtPurchase(5);
        sub.setRemainingSessions(5);
        sub = subscriptionRepository.saveAndFlush(sub);

        // Staff books for member -> 4 credits remaining
        JsonNode staffBooking = exchange(
                HttpMethod.POST, "/api/v1/bookings/staff", receptionistToken,
                Map.of("memberId", member.getId(), "classSessionId", sessionId, "subscriptionId", sub.getId()),
                201
        ).path("data");
        long bookingId = staffBooking.path("id").asLong();
        assertThat(subscriptionRepository.findById(sub.getId()).orElseThrow().getRemainingSessions()).isEqualTo(4);

        // Member cancels own booking -> credit refunded back to 5 (BR07)
        JsonNode cancelled = exchange(
                HttpMethod.POST, "/api/v1/bookings/" + bookingId + "/cancel", memberToken,
                Map.of("cancellationReason", "Schedule conflict"),
                200
        ).path("data");
        assertThat(cancelled.path("status").asText()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("creditStatus").asText()).isEqualTo("REFUNDED");
        assertThat(subscriptionRepository.findById(sub.getId()).orElseThrow().getRemainingSessions()).isEqualTo(5);

        // Member re-books and receptionist cancels on behalf of member
        JsonNode memberBooking = exchange(
                HttpMethod.POST, "/api/v1/bookings", memberToken,
                Map.of("classSessionId", sessionId, "subscriptionId", sub.getId()),
                201
        ).path("data");
        JsonNode staffCancelled = exchange(
                HttpMethod.POST,
                "/api/v1/bookings/" + memberBooking.path("id").asLong() + "/staff-cancel",
                receptionistToken,
                Map.of("cancellationReason", "Member called counter"),
                200
        ).path("data");
        assertThat(staffCancelled.path("status").asText()).isEqualTo("CANCELLED");
        assertThat(subscriptionRepository.findById(sub.getId()).orElseThrow().getRemainingSessions()).isEqualTo(5);
    }

    @Test
    void staffSubscriptionPaymentExportReportsAuditLogsUserPhoneAndSupportWorkEndToEnd() throws Exception {
        User manager = createUser(UserRole.MANAGER, uniqueEmail("gap-mgr"));
        User receptionist = createUser(UserRole.RECEPTIONIST, uniqueEmail("gap-recep"));
        String managerToken = login(manager.getEmail(), PASSWORD);
        String receptionistToken = login(receptionist.getEmail(), PASSWORD);

        // 1. Receptionist creates a member with phone, and searches by phone
        String uniquePhone = "0987" + String.valueOf(Math.abs(UUID.randomUUID().hashCode())).substring(0, 6);
        JsonNode createdMember = exchange(
                HttpMethod.POST, "/api/v1/users", receptionistToken,
                Map.of(
                        "email", uniqueEmail("walkin"),
                        "password", PASSWORD,
                        "fullName", "Walkin Customer",
                        "phone", uniquePhone,
                        "role", "MEMBER"
                ),
                201
        ).path("data");
        long memberId = createdMember.path("id").asLong();
        String memberToken = login(createdMember.path("email").asText(), PASSWORD);

        JsonNode phoneSearch = exchange(
                HttpMethod.GET, "/api/v1/users?keyword=" + uniquePhone, receptionistToken, null, 200
        ).path("data").path("items");
        assertThat(phoneSearch.size()).isEqualTo(1);
        assertThat(phoneSearch.get(0).path("id").asLong()).isEqualTo(memberId);

        // 2. Staff creates subscription for memberId, cancels a pending online payment, then pays offline
        var pkg = createPackage();
        JsonNode pendingSub = exchange(
                HttpMethod.POST, "/api/v1/subscriptions/members/" + memberId, receptionistToken,
                Map.of("membershipPackageId", pkg.getId()),
                201
        ).path("data");
        long subId = pendingSub.path("id").asLong();

        JsonNode staffSubs = exchange(
                HttpMethod.GET, "/api/v1/subscriptions/members/" + memberId, receptionistToken, null, 200
        ).path("data");
        assertThat(staffSubs.size()).isEqualTo(1);

        JsonNode vnpayPending = exchange(
                HttpMethod.POST, "/api/v1/payments/vnpay/checkout", memberToken,
                Map.of("subscriptionId", subId, "idempotencyKey", "cancel-test-" + UUID.randomUUID()),
                201
        ).path("data");
        JsonNode cancelledPay = exchange(
                HttpMethod.POST, "/api/v1/payments/" + vnpayPending.path("id").asLong() + "/cancel",
                memberToken, Map.of("reason", "Changed to cash"), 200
        ).path("data");
        assertThat(cancelledPay.path("status").asText()).isEqualTo("FAILED");

        JsonNode paidOffline = exchange(
                HttpMethod.POST, "/api/v1/payments/offline", receptionistToken,
                Map.of("subscriptionId", subId, "paymentMethod", "CASH", "idempotencyKey", "paid-" + UUID.randomUUID()),
                201
        ).path("data");
        long paidPaymentId = paidOffline.path("id").asLong();

        // Staff lists all center payments
        JsonNode centerPayments = exchange(
                HttpMethod.GET, "/api/v1/payments?status=PAID", managerToken, null, 200
        ).path("data").path("items");
        assertThat(centerPayments.size()).isGreaterThanOrEqualTo(1);

        // Staff renews subscription on behalf of member
        exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions/members/" + memberId + "/" + subId + "/renew",
                receptionistToken, null, 201
        );

        // Export Payments Excel (.xlsx) & Export Invoice PDF
        byte[] xlsxBytes = exchangeBytes("/api/v1/payments/export", managerToken);
        assertThat(xlsxBytes.length).isGreaterThan(100);
        assertThat(new String(xlsxBytes, 0, 2, StandardCharsets.US_ASCII)).isEqualTo("PK");

        byte[] pdfBytes = exchangeBytes("/api/v1/invoices/payments/" + paidPaymentId + "/export", memberToken);
        assertThat(pdfBytes.length).isGreaterThan(100);
        assertThat(new String(pdfBytes, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");

        // 3. Detailed Reports
        LocalDate today = LocalDate.now();
        exchange(HttpMethod.GET, "/api/v1/reports/revenue/series?startDate=" + today + "&endDate=" + today, managerToken, null, 200);
        exchange(HttpMethod.GET, "/api/v1/reports/registrations/series?startDate=" + today + "&endDate=" + today, managerToken, null, 200);
        exchange(HttpMethod.GET, "/api/v1/reports/revenue/by-package?startDate=" + today + "&endDate=" + today, managerToken, null, 200);
        exchange(HttpMethod.GET, "/api/v1/reports/revenue/by-payment-method?startDate=" + today + "&endDate=" + today, managerToken, null, 200);
        exchange(HttpMethod.GET, "/api/v1/reports/classes/occupancy?startDate=" + today + "&endDate=" + today, managerToken, null, 200);

        // 4. Audit logs
        JsonNode auditLogs = exchange(
                HttpMethod.GET, "/api/v1/audit-logs?action=USER_CREATED", managerToken, null, 200
        ).path("data").path("items");
        assertThat(auditLogs.size()).isGreaterThanOrEqualTo(1);
        exchange(HttpMethod.GET, "/api/v1/audit-logs", memberToken, null, 403);

        // 5. Support Request with category/priority/assignedStaff + BR30
        JsonNode ticket = exchange(
                HttpMethod.POST, "/api/v1/support-requests", memberToken,
                Map.of(
                        "subject", "Invoice issue",
                        "description", "Need tax receipt",
                        "category", "BILLING",
                        "priority", "HIGH"
                ),
                201
        ).path("data");
        long ticketId = ticket.path("id").asLong();
        assertThat(ticket.path("category").asText()).isEqualTo("BILLING");
        assertThat(ticket.path("priority").asText()).isEqualTo("HIGH");

        // OPEN -> CLOSED skipped must return 409
        exchange(
                HttpMethod.PATCH, "/api/v1/support-requests/" + ticketId + "/status", receptionistToken,
                Map.of("status", "CLOSED"),
                409
        );
        // OPEN -> IN_PROGRESS -> RESOLVED -> CLOSED
        exchange(
                HttpMethod.PATCH, "/api/v1/support-requests/" + ticketId + "/status", receptionistToken,
                Map.of("status", "IN_PROGRESS", "assignedStaffId", receptionist.getId()),
                200
        );
        exchange(
                HttpMethod.PATCH, "/api/v1/support-requests/" + ticketId + "/status", receptionistToken,
                Map.of("status", "RESOLVED", "resolution", "Sent receipt"),
                200
        );
        JsonNode closedTicket = exchange(
                HttpMethod.PATCH, "/api/v1/support-requests/" + ticketId + "/status", receptionistToken,
                Map.of("status", "CLOSED"),
                200
        ).path("data");
        assertThat(closedTicket.path("assignedStaffId").asLong()).isEqualTo(receptionist.getId());
        assertThat(closedTicket.path("status").asText()).isEqualTo("CLOSED");
    }
}
