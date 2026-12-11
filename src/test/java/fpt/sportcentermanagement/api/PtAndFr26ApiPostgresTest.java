package fpt.sportcentermanagement.api;

import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("pgtest")
@EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/sports_center_test(?:\\?.*)?"
)
class PtAndFr26ApiPostgresTest extends PostgresApiTestSupport {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Test
    void fr26CoachViewsSessionStudentsAndPtFlowRunsEndToEnd() throws Exception {
        User manager = createUser(UserRole.MANAGER, uniqueEmail("pt-mgr"));
        User coach = createUser(UserRole.COACH, uniqueEmail("pt-coach"));
        User otherCoach = createUser(UserRole.COACH, uniqueEmail("pt-other-coach"));
        User recep = createUser(UserRole.RECEPTIONIST, uniqueEmail("pt-recep"));
        User member1 = createUser(UserRole.MEMBER, uniqueEmail("pt-m1"));
        User member2 = createUser(UserRole.MEMBER, uniqueEmail("pt-m2"));

        String mgrToken = login(manager.getEmail(), PASSWORD);
        String coachToken = login(coach.getEmail(), PASSWORD);
        String otherCoachToken = login(otherCoach.getEmail(), PASSWORD);
        String recepToken = login(recep.getEmail(), PASSWORD);
        String m1Token = login(member1.getEmail(), PASSWORD);
        String m2Token = login(member2.getEmail(), PASSWORD);

        // 1. Setup Group Class + Session for FR-26 and cross-conflict verification
        long discId = exchange(HttpMethod.POST, "/api/v1/disciplines", mgrToken,
                Map.of("name", "Yoga " + UUID.randomUUID(), "description", "Mobility"), 201)
                .path("data").path("id").asLong();
        long roomId = exchange(HttpMethod.POST, "/api/v1/rooms", mgrToken,
                Map.of("name", "Studio " + UUID.randomUUID(), "capacity", 10), 201)
                .path("data").path("id").asLong();
        long classId = exchange(HttpMethod.POST, "/api/v1/sport-classes", mgrToken,
                Map.of("name", "Morning Yoga", "disciplineId", discId, "maxCapacity", 10), 201)
                .path("data").path("id").asLong();

        LocalDate targetDate = LocalDate.now(ZONE).plusDays(3);
        long groupSessionId = exchange(HttpMethod.POST, "/api/v1/class-sessions", mgrToken, Map.of(
                "sportClassId", classId,
                "coachId", coach.getId(),
                "roomId", roomId,
                "sessionDate", targetDate.toString(),
                "startTime", "09:00:00",
                "endTime", "10:00:00"
        ), 201).path("data").path("id").asLong();

        var groupPkg = createPackage();
        long groupSubId = exchange(HttpMethod.POST, "/api/v1/subscriptions", m1Token,
                Map.of("membershipPackageId", groupPkg.getId()), 201).path("data").path("id").asLong();
        exchange(HttpMethod.POST, "/api/v1/payments/offline", recepToken,
                Map.of("subscriptionId", groupSubId, "paymentMethod", "CASH", "idempotencyKey", "grp-" + UUID.randomUUID()), 201);
        exchange(HttpMethod.POST, "/api/v1/bookings", m1Token,
                Map.of("classSessionId", groupSessionId, "subscriptionId", groupSubId), 201);

        // FR-26: teaching coach & receptionist see roster, unrelated coach gets 403
        JsonNode students = exchange(HttpMethod.GET, "/api/v1/class-sessions/" + groupSessionId + "/students",
                coachToken, null, 200).path("data");
        assertThat(students.size()).isEqualTo(1);
        assertThat(students.get(0).path("memberId").asLong()).isEqualTo(member1.getId());
        exchange(HttpMethod.GET, "/api/v1/class-sessions/" + groupSessionId + "/students",
                recepToken, null, 200);
        exchange(HttpMethod.GET, "/api/v1/class-sessions/" + groupSessionId + "/students",
                otherCoachToken, null, 403);

        // 2. Manager creates PT package (default 60 min) & member1 buys it in parallel with group sub
        JsonNode ptPkg = exchange(HttpMethod.POST, "/api/v1/membership-packages", mgrToken, Map.of(
                "name", "PT 5 Pack " + UUID.randomUUID(),
                "price", 1500000,
                "durationDays", 30,
                "sessionLimit", 5,
                "isActive", true,
                "packageType", "PERSONAL_TRAINING"
        ), 201).path("data");
        assertThat(ptPkg.path("sessionDurationMinutes").asInt()).isEqualTo(60);
        long ptPkgId = ptPkg.path("id").asLong();

        JsonNode ptSub = exchange(HttpMethod.POST, "/api/v1/subscriptions", m1Token,
                Map.of("membershipPackageId", ptPkgId), 201).path("data");
        long ptSubId = ptSub.path("id").asLong();
        assertThat(ptSub.path("packageType").asText()).isEqualTo("PERSONAL_TRAINING");
        assertThat(ptSub.path("sessionDurationMinutes").asInt()).isEqualTo(60);

        exchange(HttpMethod.POST, "/api/v1/payments/offline", recepToken,
                Map.of("subscriptionId", ptSubId, "paymentMethod", "CASH", "idempotencyKey", "pt-" + UUID.randomUUID()), 201);

        // Group sub cannot book PT, PT sub cannot book Group
        exchange(HttpMethod.POST, "/api/v1/bookings", m1Token,
                Map.of("classSessionId", groupSessionId, "subscriptionId", ptSubId), 409);

        // 3. Coach sets availability 09:00-12:00 on targetDate and copies to next day
        exchange(HttpMethod.POST, "/api/v1/pt/availabilities", coachToken, Map.of(
                "availableDate", targetDate.toString(),
                "startTime", "09:00:00",
                "endTime", "12:00:00"
        ), 201);
        JsonNode copied = exchange(HttpMethod.POST, "/api/v1/pt/availabilities/copy", coachToken, Map.of(
                "sourceDate", targetDate.toString(),
                "targetDates", List.of(targetDate.plusDays(1).toString())
        ), 201).path("data");
        assertThat(copied.path("created").size()).isEqualTo(1);

        // 09:00-10:00 is blocked by group class; slots start at 10:00
        JsonNode slots = exchange(HttpMethod.GET,
                "/api/v1/pt/coaches/" + coach.getId() + "/slots?date=" + targetDate + "&subscriptionId=" + ptSubId,
                m1Token, null, 200).path("data");
        assertThat(slots.get(0).path("startTime").asText()).isEqualTo("10:00:00");

        // 4. Member1 books 10:00-11:00 PT -> credit 5 -> 4
        JsonNode ptBooking = exchange(HttpMethod.POST, "/api/v1/pt/bookings", m1Token, Map.of(
                "coachId", coach.getId(),
                "subscriptionId", ptSubId,
                "bookingDate", targetDate.toString(),
                "startTime", "10:00:00"
        ), 201).path("data");
        long ptBookingId = ptBooking.path("id").asLong();
        assertThat(ptBooking.path("status").asText()).isEqualTo("CONFIRMED");
        assertThat(ptBooking.path("creditStatus").asText()).isEqualTo("DEDUCTED");

        // Member2 slots on same date hide 10:00-11:00 without exposing member1 PII
        JsonNode m2Slots = exchange(HttpMethod.GET,
                "/api/v1/pt/coaches/" + coach.getId() + "/slots?date=" + targetDate + "&durationMinutes=60",
                m2Token, null, 200).path("data");
        assertThat(m2Slots.toString()).doesNotContain(member1.getFullName()).doesNotContain(member1.getEmail());
        assertThat(m2Slots.size()).isEqualTo(1);
        assertThat(m2Slots.get(0).path("startTime").asText()).isEqualTo("11:00:00");

        // 5. Member1 cancels >= 12h -> REFUNDED, credit back to 5
        JsonNode cancelled = exchange(HttpMethod.POST, "/api/v1/pt/bookings/" + ptBookingId + "/cancel",
                m1Token, Map.of("cancellationReason", "Rescheduling"), 200).path("data");
        assertThat(cancelled.path("status").asText()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("creditStatus").asText()).isEqualTo("REFUNDED");

        JsonNode m1Subs = exchange(HttpMethod.GET, "/api/v1/subscriptions/me", m1Token, null, 200).path("data");
        int ptRemaining = -1;
        for (JsonNode s : m1Subs) {
            if (s.path("id").asLong() == ptSubId) {
                ptRemaining = s.path("remainingSessions").asInt();
            }
        }
        assertThat(ptRemaining).isEqualTo(5);
    }
}
