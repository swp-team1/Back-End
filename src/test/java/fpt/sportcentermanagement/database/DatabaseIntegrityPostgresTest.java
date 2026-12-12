package fpt.sportcentermanagement.database;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.AttendanceStatus;
import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.TrainingPlanStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.config.JpaConfig;
import fpt.sportcentermanagement.config.PostgresPartialIndexInitializer;
import fpt.sportcentermanagement.modules.attendance.entity.AttendanceRecord;
import fpt.sportcentermanagement.modules.attendance.repository.AttendanceRecordRepository;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import fpt.sportcentermanagement.modules.discipline.repository.DisciplineRepository;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import fpt.sportcentermanagement.modules.invoice.repository.InvoiceRepository;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.training.entity.TrainingPlan;
import fpt.sportcentermanagement.modules.training.repository.TrainingPlanRepository;
import fpt.sportcentermanagement.modules.user.entity.MemberProfile;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.MemberProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@ActiveProfiles("pgtest")
class DatabaseIntegrityPostgresTest {

    @Autowired private EntityManager entityManager;
    @Autowired private UserRepository userRepository;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private MembershipPackageRepository packageRepository;
    @Autowired private MemberSubscriptionRepository subscriptionRepository;
    @Autowired private DisciplineRepository disciplineRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private SportClassRepository sportClassRepository;
    @Autowired private ClassSessionRepository classSessionRepository;
    @Autowired private ClassBookingRepository classBookingRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private AttendanceRecordRepository attendanceRecordRepository;
    @Autowired private TrainingPlanRepository trainingPlanRepository;

    @Test
    void rejectsDuplicateEmail() {
        createUser("dup@sportscenter.local", UserRole.MEMBER);
        entityManager.flush();

        assertThrows(DataIntegrityViolationException.class, () -> {
            createUser("dup@sportscenter.local", UserRole.COACH);
            entityManager.flush();
        });
    }

    @Test
    void rejectsDuplicateMemberProfileForSameUser() {
        User member = createUser("dupprofile@sportscenter.local", UserRole.MEMBER);

        MemberProfile first = new MemberProfile();
        first.setUser(member);
        first.setFitnessGoal("Weight loss");
        memberProfileRepository.saveAndFlush(first);

        assertThrows(DataIntegrityViolationException.class, () -> {
            MemberProfile duplicate = new MemberProfile();
            duplicate.setUser(member);
            duplicate.setFitnessGoal("Muscle gain");
            memberProfileRepository.saveAndFlush(duplicate);
        });
    }

    @Test
    void rejectsZeroPaymentAmount() {
        User member = createUser("zeropay@sportscenter.local", UserRole.MEMBER);
        MemberSubscription subscription = createSubscription(member);

        assertThrows(DataIntegrityViolationException.class, () -> {
            Payment payment = new Payment();
            payment.setSubscription(subscription);
            payment.setAmount(BigDecimal.ZERO);
            payment.setMethod(PaymentMethod.CASH);
            payment.setStatus(PaymentStatus.PENDING);
            payment.setCreatedBy(member);
            paymentRepository.saveAndFlush(payment);
        });
    }

    @Test
    void rejectsDuplicateActiveBookingForSameSessionAndMember() {
        entityManager.createNativeQuery(PostgresPartialIndexInitializer.CREATE_ACTIVE_BOOKING_INDEX_SQL).executeUpdate();

        User member = createUser("booker@sportscenter.local", UserRole.MEMBER);
        User coach = createUser("coach@sportscenter.local", UserRole.COACH);
        MemberSubscription subscription = createSubscription(member);
        ClassSession session = createSession(coach);

        ClassBooking first = createBooking(session, member, subscription, BookingStatus.CONFIRMED, BookingCreditStatus.DEDUCTED);
        classBookingRepository.saveAndFlush(first);

        assertThrows(DataIntegrityViolationException.class, () -> {
            ClassBooking duplicate = createBooking(session, member, subscription, BookingStatus.CONFIRMED, BookingCreditStatus.DEDUCTED);
            classBookingRepository.saveAndFlush(duplicate);
        });
    }

    @Test
    void allowsRebookingAfterCancelledBooking() {
        entityManager.createNativeQuery(PostgresPartialIndexInitializer.CREATE_ACTIVE_BOOKING_INDEX_SQL).executeUpdate();

        User member = createUser("rebooker@sportscenter.local", UserRole.MEMBER);
        User coach = createUser("recoach@sportscenter.local", UserRole.COACH);
        MemberSubscription subscription = createSubscription(member);
        ClassSession session = createSession(coach);

        ClassBooking first = createBooking(session, member, subscription, BookingStatus.CONFIRMED, BookingCreditStatus.DEDUCTED);
        first = classBookingRepository.saveAndFlush(first);

        first.setStatus(BookingStatus.CANCELLED);
        first.setCancelledBy(member);
        first.setCancelledAt(Instant.now());
        first.setCreditStatus(BookingCreditStatus.REFUNDED);
        classBookingRepository.saveAndFlush(first);

        ClassBooking rebooked = createBooking(session, member, subscription, BookingStatus.CONFIRMED, BookingCreditStatus.DEDUCTED);
        rebooked = classBookingRepository.saveAndFlush(rebooked);
        assertThat(rebooked.getId()).isNotNull();
    }

    @Test
    void rejectsDuplicateAttendanceForSameSessionAndMember() {
        User member = createUser("attendee@sportscenter.local", UserRole.MEMBER);
        User coach = createUser("attcoach@sportscenter.local", UserRole.COACH);
        ClassSession session = createSession(coach);

        AttendanceRecord first = new AttendanceRecord();
        first.setClassSession(session);
        first.setMember(member);
        first.setMarkedBy(coach);
        first.setAttendanceStatus(AttendanceStatus.PRESENT);
        first.setCheckedAt(Instant.now());
        attendanceRecordRepository.saveAndFlush(first);

        assertThrows(DataIntegrityViolationException.class, () -> {
            AttendanceRecord duplicate = new AttendanceRecord();
            duplicate.setClassSession(session);
            duplicate.setMember(member);
            duplicate.setMarkedBy(coach);
            duplicate.setAttendanceStatus(AttendanceStatus.ABSENT);
            duplicate.setCheckedAt(Instant.now());
            attendanceRecordRepository.saveAndFlush(duplicate);
        });
    }

    @Test
    void rejectsDuplicateInvoiceForSamePayment() {
        User member = createUser("payer@sportscenter.local", UserRole.MEMBER);
        MemberSubscription subscription = createSubscription(member);
        Payment payment = createPayment(member, subscription, "idem-inv-1");

        Invoice first = new Invoice();
        first.setPayment(payment);
        first.setInvoiceNumber("INV-001");
        first.setMembershipPackageName("Legacy package");
        first.setTotalAmount(new BigDecimal("100.00"));
        first.setIssuedAt(Instant.now());
        invoiceRepository.saveAndFlush(first);

        assertThrows(DataIntegrityViolationException.class, () -> {
            Invoice duplicate = new Invoice();
            duplicate.setPayment(payment);
            duplicate.setInvoiceNumber("INV-002");
            duplicate.setMembershipPackageName("Legacy package");
            duplicate.setTotalAmount(new BigDecimal("100.00"));
            duplicate.setIssuedAt(Instant.now());
            invoiceRepository.saveAndFlush(duplicate);
        });
    }

    @Test
    void allowsMultipleNullIdempotencyKeysAndRejectsDuplicateNonNullKey() {
        User member = createUser("idem@sportscenter.local", UserRole.MEMBER);
        MemberSubscription subscription = createSubscription(member);

        Payment p1 = createPayment(member, subscription, null);
        Payment p2 = createPayment(member, subscription, null);
        assertThat(p1.getId()).isNotNull();
        assertThat(p2.getId()).isNotNull();

        createPayment(member, subscription, "unique-key-1");
        assertThrows(DataIntegrityViolationException.class, () ->
                createPayment(member, subscription, "unique-key-1"));
    }

    @Test
    void rejectsInvalidForeignKeyReference() {
        org.hibernate.exception.ConstraintViolationException ex = assertThrows(
                org.hibernate.exception.ConstraintViolationException.class,
                () -> {
                    entityManager.createNativeQuery(
                            "INSERT INTO sport_classes (name, discipline_id, max_capacity, is_active, created_at, updated_at) " +
                                    "VALUES ('Invalid Class', 999999, 10, true, now(), now())")
                            .executeUpdate();
                    entityManager.flush();
                });
        assertThat(ex.getSQLState()).isEqualTo("23503");
    }

    @Test
    void rejectsNonPositiveRoomCapacity() {
        assertThrows(DataIntegrityViolationException.class, () -> {
            Room room = new Room();
            room.setName("Zero Room");
            room.setCapacity(0);
            roomRepository.saveAndFlush(room);
        });
    }

    @Test
    void rejectsNegativePackagePrice() {
        assertThrows(DataIntegrityViolationException.class, () -> {
            MembershipPackage pkg = new MembershipPackage();
            pkg.setName("Invalid Price");
            pkg.setPrice(new BigDecimal("-10.00"));
            pkg.setDurationDays(30);
            packageRepository.saveAndFlush(pkg);
        });
    }

    @Test
    void rejectsSubscriptionEndDateBeforeStartDate() {
        User member = createUser("subdate@sportscenter.local", UserRole.MEMBER);
        MembershipPackage pkg = createPackage("Date Check Pkg");

        assertThrows(DataIntegrityViolationException.class, () -> {
            MemberSubscription sub = new MemberSubscription();
            sub.setMember(member);
            sub.setMembershipPackage(pkg);
            sub.setStatus(SubscriptionStatus.PENDING_PAYMENT);
            sub.setStartDate(LocalDate.of(2026, 12, 10));
            sub.setEndDate(LocalDate.of(2026, 12, 5));
            sub.setPriceAtPurchase(new BigDecimal("100.00"));
            sub.setDurationDaysAtPurchase(30);
            subscriptionRepository.saveAndFlush(sub);
        });
    }

    @Test
    void rejectsSessionEndTimeNotAfterStartTime() {
        User coach = createUser("timecoach@sportscenter.local", UserRole.COACH);
        Discipline discipline = createDiscipline("Pilates");
        Room room = createRoom("Studio B", 15);
        SportClass sportClass = createSportClass("Pilates Core", discipline, 15);

        assertThrows(DataIntegrityViolationException.class, () -> {
            ClassSession session = new ClassSession();
            session.setSportClass(sportClass);
            session.setCoach(coach);
            session.setRoom(room);
            session.setSessionDate(LocalDate.of(2026, 12, 8));
            session.setStartTime(LocalTime.of(10, 0));
            session.setEndTime(LocalTime.of(10, 0));
            session.setCapacity(15);
            session.setStatus(ClassSessionStatus.SCHEDULED);
            classSessionRepository.saveAndFlush(session);
        });
    }

    @Test
    void rejectsSessionBookingsExceedingCapacity() {
        User coach = createUser("capcoach@sportscenter.local", UserRole.COACH);
        Discipline discipline = createDiscipline("Spin");
        Room room = createRoom("Spin Room", 10);
        SportClass sportClass = createSportClass("Morning Spin", discipline, 10);

        assertThrows(DataIntegrityViolationException.class, () -> {
            ClassSession session = new ClassSession();
            session.setSportClass(sportClass);
            session.setCoach(coach);
            session.setRoom(room);
            session.setSessionDate(LocalDate.of(2026, 12, 9));
            session.setStartTime(LocalTime.of(8, 0));
            session.setEndTime(LocalTime.of(9, 0));
            session.setCapacity(10);
            session.setCurrentBookings(11);
            session.setStatus(ClassSessionStatus.SCHEDULED);
            classSessionRepository.saveAndFlush(session);
        });
    }

    @Test
    void rejectsTrainingPlanWithBothTargetsSet() {
        User coach = createUser("plancoach@sportscenter.local", UserRole.COACH);
        User member = createUser("planmember@sportscenter.local", UserRole.MEMBER);
        Discipline discipline = createDiscipline("CrossFit");
        SportClass sportClass = createSportClass("CrossFit WOD", discipline, 12);

        assertThrows(DataIntegrityViolationException.class, () -> {
            TrainingPlan plan = new TrainingPlan();
            plan.setCoach(coach);
            plan.setCreatedBy(coach);
            plan.setMember(member);
            plan.setSportClass(sportClass);
            plan.setTitle("Invalid Dual Target Plan");
            plan.setStatus(TrainingPlanStatus.DRAFT);
            trainingPlanRepository.saveAndFlush(plan);
        });
    }

    @Test
    void rejectsTrainingPlanWithNoTargetSet() {
        User coach = createUser("plancoach2@sportscenter.local", UserRole.COACH);

        assertThrows(DataIntegrityViolationException.class, () -> {
            TrainingPlan plan = new TrainingPlan();
            plan.setCoach(coach);
            plan.setCreatedBy(coach);
            plan.setTitle("Invalid No Target Plan");
            plan.setStatus(TrainingPlanStatus.DRAFT);
            trainingPlanRepository.saveAndFlush(plan);
        });
    }

    private User createUser(String email, UserRole role) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("$2a$10$hash");
        user.setFullName(email);
        user.setRole(role);
        user.setAccountStatus(AccountStatus.ACTIVE);
        return userRepository.save(user);
    }

    private MembershipPackage createPackage(String name) {
        MembershipPackage pkg = new MembershipPackage();
        pkg.setName(name);
        pkg.setPrice(new BigDecimal("100.00"));
        pkg.setDurationDays(30);
        pkg.setSessionLimit(10);
        return packageRepository.save(pkg);
    }

    private MemberSubscription createSubscription(User member) {
        MembershipPackage pkg = createPackage("Pkg-" + member.getEmail());
        MemberSubscription sub = new MemberSubscription();
        sub.setMember(member);
        sub.setMembershipPackage(pkg);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setStartDate(LocalDate.of(2026, 12, 1));
        sub.setEndDate(LocalDate.of(2026, 12, 31));
        sub.setRemainingSessions(10);
        sub.setPriceAtPurchase(new BigDecimal("100.00"));
        sub.setDurationDaysAtPurchase(30);
        sub.setSessionLimitAtPurchase(10);
        return subscriptionRepository.save(sub);
    }

    private Discipline createDiscipline(String name) {
        Discipline d = new Discipline();
        d.setName(name);
        return disciplineRepository.save(d);
    }

    private Room createRoom(String name, int capacity) {
        Room r = new Room();
        r.setName(name);
        r.setCapacity(capacity);
        return roomRepository.save(r);
    }

    private SportClass createSportClass(String name, Discipline discipline, int maxCapacity) {
        SportClass sc = new SportClass();
        sc.setName(name);
        sc.setDiscipline(discipline);
        sc.setMaxCapacity(maxCapacity);
        return sportClassRepository.save(sc);
    }

    private ClassSession createSession(User coach) {
        Discipline discipline = createDiscipline("Disc-" + coach.getEmail());
        Room room = createRoom("Room-" + coach.getEmail(), 20);
        SportClass sportClass = createSportClass("Class-" + coach.getEmail(), discipline, 20);
        ClassSession session = new ClassSession();
        session.setSportClass(sportClass);
        session.setCoach(coach);
        session.setRoom(room);
        session.setSessionDate(LocalDate.of(2026, 12, 10));
        session.setStartTime(LocalTime.of(9, 0));
        session.setEndTime(LocalTime.of(10, 0));
        session.setCapacity(20);
        session.setStatus(ClassSessionStatus.SCHEDULED);
        return classSessionRepository.save(session);
    }

    private Payment createPayment(User member, MemberSubscription sub, String idempotencyKey) {
        Payment p = new Payment();
        p.setSubscription(sub);
        p.setAmount(new BigDecimal("100.00"));
        p.setMethod(PaymentMethod.CASH);
        p.setStatus(PaymentStatus.PAID);
        p.setIdempotencyKey(idempotencyKey);
        p.setCreatedBy(member);
        p.setPaidAt(Instant.now());
        return paymentRepository.saveAndFlush(p);
    }

    private ClassBooking createBooking(
            ClassSession session,
            User member,
            MemberSubscription subscription,
            BookingStatus status,
            BookingCreditStatus creditStatus) {
        ClassBooking booking = new ClassBooking();
        booking.setClassSession(session);
        booking.setMember(member);
        booking.setSubscription(subscription);
        booking.setCreatedBy(member);
        booking.setStatus(status);
        booking.setBookedAt(Instant.now());
        booking.setCreditStatus(creditStatus);
        return booking;
    }
}
