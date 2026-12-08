package fpt.sportcentermanagement.api;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import fpt.sportcentermanagement.modules.discipline.repository.DisciplineRepository;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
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

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("pgtest")
@EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/sports_center_test(?:\\?.*)?"
)
class BookingApiPostgresTest extends PostgresApiTestSupport {

    private static final ZoneId CENTER_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired
    private DisciplineRepository disciplineRepository;

    @Autowired
    private SportClassRepository sportClassRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private ClassSessionRepository classSessionRepository;

    @Autowired
    private MemberSubscriptionRepository subscriptionRepository;

    @Autowired
    private ClassBookingRepository bookingRepository;

    @Test
    void memberBooksFutureSessionAndCreditIsPersisted() throws Exception {
        User member = createUser(UserRole.MEMBER, uniqueEmail("booking-member"));
        String memberToken = login(member.getEmail(), PASSWORD);
        var membershipPackage = createPackage();
        LocalDate sessionDate = LocalDate.now(CENTER_ZONE).plusDays(2);

        MemberSubscription subscription = new MemberSubscription();
        subscription.setMember(member);
        subscription.setMembershipPackage(membershipPackage);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setStartDate(LocalDate.now(CENTER_ZONE));
        subscription.setEndDate(LocalDate.now(CENTER_ZONE).plusDays(30));
        subscription.setPriceAtPurchase(membershipPackage.getPrice());
        subscription.setDurationDaysAtPurchase(30);
        subscription.setSessionLimitAtPurchase(4);
        subscription.setRemainingSessions(4);
        subscription = subscriptionRepository.saveAndFlush(subscription);

        Discipline discipline = new Discipline();
        discipline.setName("Harness Discipline " + java.util.UUID.randomUUID());
        discipline = disciplineRepository.saveAndFlush(discipline);

        SportClass sportClass = new SportClass();
        sportClass.setName("Harness Class " + java.util.UUID.randomUUID());
        sportClass.setDiscipline(discipline);
        sportClass.setMaxCapacity(10);
        sportClass = sportClassRepository.saveAndFlush(sportClass);

        Room room = new Room();
        room.setName("Harness Room " + java.util.UUID.randomUUID());
        room.setCapacity(10);
        room = roomRepository.saveAndFlush(room);

        User coach = createUser(UserRole.COACH, uniqueEmail("booking-coach"));
        ClassSession session = new ClassSession();
        session.setSportClass(sportClass);
        session.setCoach(coach);
        session.setRoom(room);
        session.setSessionDate(sessionDate);
        session.setStartTime(LocalTime.of(12, 0));
        session.setEndTime(LocalTime.of(13, 0));
        session.setCapacity(10);
        session.setStatus(ClassSessionStatus.SCHEDULED);
        session = classSessionRepository.saveAndFlush(session);

        long sessionId = session.getId();
        long subscriptionId = subscription.getId();
        JsonNode bookingResponse = exchange(
                HttpMethod.POST,
                "/api/v1/bookings",
                memberToken,
                Map.of("classSessionId", sessionId, "subscriptionId", subscriptionId),
                201
        ).path("data");

        assertThat(bookingResponse.path("status").asText()).isEqualTo(BookingStatus.CONFIRMED.name());
        assertThat(bookingRepository.existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
                sessionId,
                member.getId(),
                BookingStatus.CONFIRMED
        )).isTrue();
        assertThat(subscriptionRepository.findById(subscriptionId)
                .orElseThrow().getRemainingSessions()).isEqualTo(3);

        JsonNode memberBookings = exchange(
                HttpMethod.GET,
                "/api/v1/bookings/me",
                memberToken,
                null,
                200
        ).path("data");
        assertThat(memberBookings.isArray()).isTrue();
        assertThat(memberBookings.size()).isEqualTo(1);

        exchange(
                HttpMethod.POST,
                "/api/v1/bookings",
                memberToken,
                Map.of("classSessionId", sessionId, "subscriptionId", subscriptionId),
                409
        );
        assertThat(classSessionRepository.findById(sessionId)
                .orElseThrow().getCurrentBookings()).isEqualTo(1);

        exchange(
                HttpMethod.POST,
                "/api/v1/bookings",
                null,
                Map.of("classSessionId", sessionId, "subscriptionId", subscriptionId),
                401
        );
    }
}
