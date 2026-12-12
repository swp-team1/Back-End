package fpt.sportcentermanagement.database;

import fpt.sportcentermanagement.common.enums.AIConversationType;
import fpt.sportcentermanagement.common.enums.AIMessageSenderType;
import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.AttendanceStatus;
import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
import fpt.sportcentermanagement.common.enums.TrainingPlanStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.config.JpaConfig;
import fpt.sportcentermanagement.modules.ai.entity.AIConversation;
import fpt.sportcentermanagement.modules.ai.entity.AIMessage;
import fpt.sportcentermanagement.modules.ai.repository.AIConversationRepository;
import fpt.sportcentermanagement.modules.ai.repository.AIMessageRepository;
import fpt.sportcentermanagement.modules.attendance.entity.AttendanceRecord;
import fpt.sportcentermanagement.modules.attendance.repository.AttendanceRecordRepository;
import fpt.sportcentermanagement.modules.audit.entity.AuditLog;
import fpt.sportcentermanagement.modules.audit.repository.AuditLogRepository;
import fpt.sportcentermanagement.modules.auth.entity.PasswordResetToken;
import fpt.sportcentermanagement.modules.auth.entity.RefreshToken;
import fpt.sportcentermanagement.modules.auth.repository.PasswordResetTokenRepository;
import fpt.sportcentermanagement.modules.auth.repository.RefreshTokenRepository;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassScheduleRule;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassScheduleRuleRepository;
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
import fpt.sportcentermanagement.modules.notification.entity.Notification;
import fpt.sportcentermanagement.modules.notification.repository.NotificationRepository;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.support.entity.SupportRequest;
import fpt.sportcentermanagement.modules.support.repository.SupportRequestRepository;
import fpt.sportcentermanagement.modules.training.entity.TrainingPlan;
import fpt.sportcentermanagement.modules.training.entity.TrainingPlanAssignment;
import fpt.sportcentermanagement.modules.training.entity.TrainingRecord;
import fpt.sportcentermanagement.modules.training.repository.TrainingPlanAssignmentRepository;
import fpt.sportcentermanagement.modules.training.repository.TrainingPlanRepository;
import fpt.sportcentermanagement.modules.training.repository.TrainingRecordRepository;
import fpt.sportcentermanagement.modules.user.entity.CoachProfile;
import fpt.sportcentermanagement.modules.user.entity.MemberProfile;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.CoachProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.MemberProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@ActiveProfiles("pgtest")
class EntityMappingPostgresTest {

    @Autowired private EntityManager entityManager;
    @Autowired private UserRepository userRepository;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private CoachProfileRepository coachProfileRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired private MembershipPackageRepository membershipPackageRepository;
    @Autowired private MemberSubscriptionRepository memberSubscriptionRepository;
    @Autowired private DisciplineRepository disciplineRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private SportClassRepository sportClassRepository;
    @Autowired private ClassScheduleRuleRepository classScheduleRuleRepository;
    @Autowired private ClassSessionRepository classSessionRepository;
    @Autowired private ClassBookingRepository classBookingRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private AttendanceRecordRepository attendanceRecordRepository;
    @Autowired private TrainingPlanRepository trainingPlanRepository;
    @Autowired private TrainingPlanAssignmentRepository trainingPlanAssignmentRepository;
    @Autowired private TrainingRecordRepository trainingRecordRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private SupportRequestRepository supportRequestRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AIConversationRepository aiConversationRepository;
    @Autowired private AIMessageRepository aiMessageRepository;

    @Test
    void persistsAndLoadsAll24EntitiesWithRelationshipsEnumsTypesAndJsonb() throws Exception {
        User member = saveUser("member@sportscenter.local", UserRole.MEMBER, "Member One");
        User coach = saveUser("coach@sportscenter.local", UserRole.COACH, "Coach One");
        User receptionist = saveUser("reception@sportscenter.local", UserRole.RECEPTIONIST, "Reception One");

        MemberProfile memberProfile = new MemberProfile();
        memberProfile.setUser(member);
        memberProfile.setFitnessGoal("Improve endurance");
        memberProfile.setExperienceLevel("BEGINNER");
        memberProfile = memberProfileRepository.save(memberProfile);

        CoachProfile coachProfile = new CoachProfile();
        coachProfile.setUser(coach);
        coachProfile.setSpecialization("Strength & Conditioning");
        coachProfile.setBio("Certified coach");
        coachProfile = coachProfileRepository.save(coachProfile);

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(member);
        refreshToken.setTokenHash("sha256_refresh_hash");
        refreshToken.setExpiresAt(Instant.now().plusSeconds(3600));
        refreshToken = refreshTokenRepository.save(refreshToken);

        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUser(member);
        resetToken.setTokenHash("sha256_reset_hash");
        resetToken.setExpiresAt(Instant.now().plusSeconds(900));
        resetToken = passwordResetTokenRepository.save(resetToken);

        MembershipPackage pkg = new MembershipPackage();
        pkg.setName("Monthly Pro");
        pkg.setDescription("12 sessions per month");
        pkg.setPrice(new BigDecimal("1499000.50"));
        pkg.setDurationDays(30);
        pkg.setSessionLimit(12);
        pkg = membershipPackageRepository.save(pkg);

        MemberSubscription subscription = new MemberSubscription();
        subscription.setMember(member);
        subscription.setMembershipPackage(pkg);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setStartDate(LocalDate.of(2026, 12, 1));
        subscription.setEndDate(LocalDate.of(2026, 12, 31));
        subscription.setRemainingSessions(12);
        subscription.setPriceAtPurchase(new BigDecimal("1499000.50"));
        subscription.setDurationDaysAtPurchase(30);
        subscription.setSessionLimitAtPurchase(12);
        subscription.setActivatedAt(Instant.now());
        subscription = memberSubscriptionRepository.save(subscription);

        Discipline discipline = new Discipline();
        discipline.setName("Boxing");
        discipline.setDescription("Boxing fundamentals");
        discipline = disciplineRepository.save(discipline);

        Room room = new Room();
        room.setName("Ring A");
        room.setCapacity(20);
        room = roomRepository.save(room);

        SportClass sportClass = new SportClass();
        sportClass.setName("Evening Boxing");
        sportClass.setDiscipline(discipline);
        sportClass.setMaxCapacity(16);
        sportClass = sportClassRepository.save(sportClass);

        ClassScheduleRule scheduleRule = new ClassScheduleRule();
        scheduleRule.setSportClass(sportClass);
        scheduleRule.setDayOfWeek(DayOfWeek.MONDAY);
        scheduleRule.setStartTime(LocalTime.of(18, 0));
        scheduleRule.setEndTime(LocalTime.of(19, 30));
        scheduleRule.setEffectiveFrom(LocalDate.of(2026, 12, 1));
        scheduleRule.setCoach(coach);
        scheduleRule.setRoom(room);
        scheduleRule = classScheduleRuleRepository.save(scheduleRule);

        ClassSession session = new ClassSession();
        session.setSportClass(sportClass);
        session.setScheduleRule(scheduleRule);
        session.setCoach(coach);
        session.setRoom(room);
        session.setSessionDate(LocalDate.of(2026, 12, 7));
        session.setStartTime(LocalTime.of(18, 0));
        session.setEndTime(LocalTime.of(19, 30));
        session.setCapacity(16);
        session.setCurrentBookings(1);
        session.setStatus(ClassSessionStatus.SCHEDULED);
        session = classSessionRepository.save(session);

        ClassBooking booking = new ClassBooking();
        booking.setClassSession(session);
        booking.setMember(member);
        booking.setSubscription(subscription);
        booking.setCreatedBy(receptionist);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setBookedAt(Instant.now());
        booking.setCreditStatus(BookingCreditStatus.DEDUCTED);
        booking = classBookingRepository.save(booking);

        Payment payment = new Payment();
        payment.setSubscription(subscription);
        payment.setAmount(new BigDecimal("1499000.50"));
        payment.setMethod(PaymentMethod.BANK_TRANSFER);
        payment.setStatus(PaymentStatus.PAID);
        payment.setTransactionReference("legacy-online-tx-1001");
        payment.setIdempotencyKey("IDEM-1001");
        payment.setCreatedBy(member);
        payment.setReceivedBy(receptionist);
        payment.setPaidAt(Instant.now());
        payment = paymentRepository.save(payment);

        Invoice invoice = new Invoice();
        invoice.setPayment(payment);
        invoice.setInvoiceNumber("INV-2026-0001");
        invoice.setMembershipPackageName(pkg.getName());
        invoice.setTotalAmount(new BigDecimal("1499000.50"));
        invoice.setIssuedAt(Instant.now());
        invoice = invoiceRepository.save(invoice);

        AttendanceRecord attendance = new AttendanceRecord();
        attendance.setClassSession(session);
        attendance.setMember(member);
        attendance.setMarkedBy(coach);
        attendance.setAttendanceStatus(AttendanceStatus.PRESENT);
        attendance.setCheckedAt(Instant.now());
        attendance = attendanceRecordRepository.save(attendance);

        TrainingPlan memberPlan = new TrainingPlan();
        memberPlan.setCoach(coach);
        memberPlan.setCreatedBy(coach);
        memberPlan.setMember(member);
        memberPlan.setTitle("4-Week Conditioning");
        memberPlan.setGoal("Increase stamina");
        memberPlan.setStartDate(LocalDate.of(2026, 12, 1));
        memberPlan.setEndDate(LocalDate.of(2026, 12, 28));
        memberPlan.setStatus(TrainingPlanStatus.ACTIVE);
        memberPlan = trainingPlanRepository.save(memberPlan);

        TrainingPlanAssignment assignment = new TrainingPlanAssignment();
        assignment.setTrainingPlan(memberPlan);
        assignment.setTitle("Shadow Boxing 5x3min");
        assignment.setDueDate(LocalDate.of(2026, 12, 10));
        assignment = trainingPlanAssignmentRepository.save(assignment);

        TrainingRecord record = new TrainingRecord();
        record.setTrainingPlan(memberPlan);
        record.setMember(member);
        record.setCoach(coach);
        record.setClassSession(session);
        record.setResult("Completed all 5 rounds");
        record.setCoachComment("Good footwork");
        record = trainingRecordRepository.save(record);

        Notification notification = new Notification();
        notification.setRecipient(member);
        notification.setType(NotificationType.PAYMENT_CONFIRMED);
        notification.setTitle("Payment Confirmed");
        notification.setMessage("Your subscription is now active.");
        notification = notificationRepository.save(notification);

        SupportRequest supportRequest = new SupportRequest();
        supportRequest.setMember(member);
        supportRequest.setCreatedBy(member);
        supportRequest.setHandledBy(receptionist);
        supportRequest.setSubject("Locker question");
        supportRequest.setDescription("Need locker assignment");
        supportRequest.setStatus(SupportRequestStatus.OPEN);
        supportRequest = supportRequestRepository.save(supportRequest);

        AuditLog auditLog = new AuditLog();
        auditLog.setActor(receptionist);
        auditLog.setAction("CONFIRM_PAYMENT");
        auditLog.setEntityType("Payment");
        auditLog.setEntityId(payment.getId());
        auditLog.setOldData(Map.of("status", "PENDING"));
        auditLog.setNewData(Map.of("status", "PAID", "amount", "1499000.50"));
        auditLog = auditLogRepository.save(auditLog);

        AIConversation conversation = new AIConversation();
        conversation.setMember(member);
        conversation.setType(AIConversationType.RECOMMENDATION);
        conversation.setTitle("Workout Routine Advice");
        conversation = aiConversationRepository.save(conversation);

        AIMessage aiMessage = new AIMessage();
        aiMessage.setConversation(conversation);
        aiMessage.setSenderType(AIMessageSenderType.USER);
        aiMessage.setContent("Suggest a 3-day boxing conditioning split.");
        aiMessage = aiMessageRepository.save(aiMessage);

        entityManager.flush();
        entityManager.clear();

        // Verify persistence, EnumType.STRING storage, BigDecimal precision, LocalDate/LocalTime, JSONB, and @JsonIgnore
        User reloadedMember = userRepository.findById(member.getId()).orElseThrow();
        assertThat(reloadedMember.getRole()).isEqualTo(UserRole.MEMBER);
        assertThat(reloadedMember.getCreatedAt()).isNotNull();
        assertThat(reloadedMember.getUpdatedAt()).isNotNull();

        Object roleColumn = entityManager.createNativeQuery("SELECT role FROM users WHERE id = :id")
                .setParameter("id", member.getId())
                .getSingleResult();
        assertThat(roleColumn).isEqualTo("MEMBER");

        ObjectMapper mapper = JsonMapper.builder().build();
        String serializedUser = mapper.writeValueAsString(reloadedMember);
        assertThat(serializedUser).doesNotContain("password");
        assertThat(serializedUser).doesNotContain("$2a$");

        assertThat(memberProfileRepository.findByUserId(member.getId())).isPresent();
        assertThat(coachProfileRepository.findByUserId(coach.getId())).isPresent();
        assertThat(refreshTokenRepository.findByTokenHash(refreshToken.getTokenHash())).isPresent();
        assertThat(passwordResetTokenRepository.findByTokenHash(resetToken.getTokenHash())).isPresent();

        Invoice reloadedInvoice = invoiceRepository.findByPaymentId(payment.getId()).orElseThrow();
        assertThat(reloadedInvoice.getTotalAmount()).isEqualByComparingTo("1499000.50");

        ClassScheduleRule reloadedRule = classScheduleRuleRepository.findById(scheduleRule.getId()).orElseThrow();
        assertThat(reloadedRule.getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
        assertThat(reloadedRule.getStartTime()).isEqualTo(LocalTime.of(18, 0));

        AuditLog reloadedAudit = auditLogRepository.findById(auditLog.getId()).orElseThrow();
        assertThat(reloadedAudit.getOldData()).containsEntry("status", "PENDING");
        assertThat(reloadedAudit.getNewData()).containsEntry("status", "PAID");

        assertThat(classSessionRepository.findByScheduleRuleId(scheduleRule.getId())).hasSize(1);
        assertThat(classBookingRepository.existsByClassSessionIdAndMemberId(session.getId(), member.getId())).isTrue();
        assertThat(attendanceRecordRepository.findByClassSessionId(session.getId())).hasSize(1);
        assertThat(trainingPlanAssignmentRepository.findByTrainingPlanId(memberPlan.getId())).hasSize(1);
        assertThat(trainingRecordRepository.findByMemberId(member.getId())).hasSize(1);
        assertThat(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(member.getId())).hasSize(1);
        assertThat(supportRequestRepository.findByMemberId(member.getId())).hasSize(1);
        assertThat(aiMessageRepository.findByConversationIdOrderByCreatedAtAsc(conversation.getId())).hasSize(1);
        assertThat(booking.getId()).isNotNull();
        assertThat(record.getId()).isNotNull();
        assertThat(assignment.getId()).isNotNull();
        assertThat(notification.getId()).isNotNull();
        assertThat(supportRequest.getId()).isNotNull();
        assertThat(aiMessage.getId()).isNotNull();
    }

    private User saveUser(String email, UserRole role, String fullName) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("$2a$10$hashedPasswordExample");
        user.setFullName(fullName);
        user.setRole(role);
        user.setAccountStatus(AccountStatus.ACTIVE);
        return userRepository.save(user);
    }
}
