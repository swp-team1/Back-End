package fpt.sportcentermanagement.api;

import fpt.sportcentermanagement.common.enums.OtpPurpose;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.auth.repository.EmailOtpTokenRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("pgtest")
@EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/sports_center_test(?:\\?.*)?"
)
class AllFlowsPhase08AndOtpPostgresTest extends PostgresApiTestSupport {

    @Autowired private EmailOtpTokenRepository otpTokenRepository;
    @Autowired private MemberSubscriptionRepository subscriptionRepository;
    @Autowired private JwtService jwtService;

    @Test
    void emailOtpAttendanceTrainingAndAiCoachAuthorizationWorkEndToEnd() throws Exception {
        // 1. Register + Email OTP token persisted + login blocked until verified
        String email = uniqueEmail("otp-member");
        String memberIdStr = registerMember(email);
        long memberId = Long.parseLong(memberIdStr);
        exchange(
                HttpMethod.POST, "/api/v1/auth/login", null,
                Map.of("email", email, "password", PASSWORD),
                403
        );

        exchange(
                HttpMethod.POST, "/api/v1/auth/otp/send", null,
                Map.of("email", email, "purpose", "EMAIL_VERIFICATION"),
                200
        );
        var storedOtp = otpTokenRepository
                .findTopByEmailIgnoreCaseAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(
                        email, OtpPurpose.EMAIL_VERIFICATION
                )
                .orElseThrow();
        assertThat(storedOtp.getCodeHash()).isNotBlank();

        // Wrong code increments attempts
        exchange(
                HttpMethod.POST, "/api/v1/auth/otp/verify", null,
                Map.of("email", email, "purpose", "EMAIL_VERIFICATION", "otp", "000000"),
                400
        );
        // Set known OTP hash to verify successful verification marks emailVerifiedAt
        storedOtp.setCodeHash(jwtService.hashToken("123456"));
        otpTokenRepository.saveAndFlush(storedOtp);

        JsonNode verifyRes = exchange(
                HttpMethod.POST, "/api/v1/auth/otp/verify", null,
                Map.of("email", email, "purpose", "EMAIL_VERIFICATION", "otp", "123456"),
                200
        ).path("data");
        assertThat(verifyRes.path("verified").asBoolean()).isTrue();
        assertThat(userRepository.findById(memberId).orElseThrow().isEmailVerified()).isTrue();
        String memberToken = login(email, PASSWORD);

        // 2. Setup Manager, Coach, Discipline, Room, Class, Session & Booking
        User manager = createUser(UserRole.MANAGER, uniqueEmail("p8-mgr"));
        User coach = createUser(UserRole.COACH, uniqueEmail("p8-coach"));
        String managerToken = login(manager.getEmail(), PASSWORD);
        String coachToken = login(coach.getEmail(), PASSWORD);

        long discId = exchange(
                HttpMethod.POST, "/api/v1/disciplines", managerToken,
                Map.of("name", "Boxing " + UUID.randomUUID()),
                201
        ).path("data").path("id").asLong();
        long roomId = exchange(
                HttpMethod.POST, "/api/v1/rooms", managerToken,
                Map.of("name", "Ring " + UUID.randomUUID(), "capacity", 10),
                201
        ).path("data").path("id").asLong();
        long classId = exchange(
                HttpMethod.POST, "/api/v1/sport-classes", managerToken,
                Map.of("name", "Evening Boxing " + UUID.randomUUID(), "disciplineId", discId, "maxCapacity", 10),
                201
        ).path("data").path("id").asLong();

        ZoneId centerZone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate sessionDate = LocalDate.now(centerZone);
        LocalTime startTime = LocalTime.now(centerZone).plusMinutes(10);
        LocalTime endTime = startTime.plusMinutes(30);
        long sessionId = exchange(
                HttpMethod.POST, "/api/v1/class-sessions", managerToken,
                Map.of(
                        "sportClassId", classId,
                        "coachId", coach.getId(),
                        "roomId", roomId,
                        "sessionDate", sessionDate.toString(),
                        "startTime", startTime.withNano(0).toString(),
                        "endTime", endTime.withNano(0).toString()
                ),
                201
        ).path("data").path("id").asLong();

        var pkg = createPackage();
        MemberSubscription sub = new MemberSubscription();
        sub.setMember(userRepository.findById(memberId).orElseThrow());
        sub.setMembershipPackage(pkg);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setStartDate(LocalDate.now());
        sub.setEndDate(LocalDate.now().plusDays(30));
        sub.setPriceAtPurchase(pkg.getPrice());
        sub.setDurationDaysAtPurchase(30);
        sub.setSessionLimitAtPurchase(5);
        sub.setRemainingSessions(5);
        sub = subscriptionRepository.saveAndFlush(sub);

        exchange(
                HttpMethod.POST, "/api/v1/bookings", memberToken,
                Map.of("classSessionId", sessionId, "subscriptionId", sub.getId()),
                201
        );

        // 3. Attendance check-in + queries
        JsonNode checkIn = exchange(
                HttpMethod.POST, "/api/v1/attendance/check-in", coachToken,
                Map.of("classSessionId", sessionId, "memberId", memberId),
                201
        ).path("data");
        assertThat(checkIn.path("status").asText()).isEqualTo("PRESENT");

        assertThat(exchange(
                HttpMethod.GET, "/api/v1/attendance/sessions/" + sessionId, coachToken, null, 200
        ).path("data").size()).isEqualTo(1);
        assertThat(exchange(
                HttpMethod.GET, "/api/v1/attendance/me", memberToken, null, 200
        ).path("data").size()).isEqualTo(1);

        // 4. Training Plan, Coach Member Lookup, Assignment, Progress Update, Record
        JsonNode allCoachMembers = exchange(
                HttpMethod.GET, "/api/v1/training/members", coachToken, null, 200
        ).path("data");
        assertThat(allCoachMembers.size()).isGreaterThanOrEqualTo(1);
        JsonNode classCoachMembers = exchange(
                HttpMethod.GET, "/api/v1/training/members?sportClassId=" + classId, coachToken, null, 200
        ).path("data");
        assertThat(classCoachMembers.size()).isEqualTo(1);
        assertThat(classCoachMembers.get(0).path("id").asLong()).isEqualTo(memberId);
        exchange(HttpMethod.GET, "/api/v1/training/members", memberToken, null, 403);

        long planId = exchange(
                HttpMethod.POST, "/api/v1/training/plans", coachToken,
                Map.of(
                        "memberId", memberId,
                        "title", "Cardio & Bag Work",
                        "goal", "Stamina",
                        "startDate", LocalDate.now().toString(),
                        "endDate", LocalDate.now().plusDays(14).toString()
                ),
                201
        ).path("data").path("id").asLong();

        exchange(
                HttpMethod.PATCH, "/api/v1/training/plans/" + planId + "/status", coachToken,
                Map.of("status", "ACTIVE"),
                200
        );

        long assignmentId = exchange(
                HttpMethod.POST, "/api/v1/training/plans/" + planId + "/assignments", coachToken,
                Map.of("title", "Shadow Boxing 20m", "dueDate", LocalDate.now().plusDays(2).toString()),
                201
        ).path("data").path("id").asLong();

        JsonNode updatedAssignment = exchange(
                HttpMethod.PATCH, "/api/v1/training/assignments/" + assignmentId + "/status", memberToken,
                Map.of("status", "COMPLETED"),
                200
        ).path("data");
        assertThat(updatedAssignment.path("status").asText()).isEqualTo("COMPLETED");

        exchange(
                HttpMethod.POST, "/api/v1/training/plans/" + planId + "/records", coachToken,
                Map.of(
                        "memberId", memberId,
                        "result", "Completed 5 rounds",
                        "coachComment", "Good pace"
                ),
                201
        );
        assertThat(exchange(
                HttpMethod.GET, "/api/v1/training/records/me", memberToken, null, 200
        ).path("data").size()).isEqualTo(1);

        // 5. AI endpoints allow both MEMBER and COACH (503 when AI_API_KEY is unset in pgtest, not 403)
        exchange(
                HttpMethod.POST, "/api/v1/ai/chat", coachToken,
                Map.of("message", "Gợi ý bài khởi động cho lớp boxing?"),
                503
        );
        exchange(HttpMethod.GET, "/api/v1/ai/conversations", coachToken, null, 200);
        exchange(HttpMethod.GET, "/api/v1/ai/conversations", memberToken, null, 200);
    }
}
