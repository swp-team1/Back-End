package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassScheduleRule;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassScheduleRuleRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClassScheduleRuleServiceTest {

    private static final ZoneId CENTER_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Mock private ClassScheduleRuleRepository ruleRepository;
    @Mock private SportClassRepository sportClassRepository;
    @Mock private UserRepository userRepository;
    @Mock private RoomRepository roomRepository;
    @Mock private ClassSessionRepository sessionRepository;
    @Mock private ClassSessionService classSessionService;

    private ClassScheduleRuleService service;
    private ClassScheduleRule rule;

    @BeforeEach
    void setUp() {
        service = new ClassScheduleRuleService(
                ruleRepository,
                sportClassRepository,
                userRepository,
                roomRepository,
                sessionRepository,
                classSessionService
        );

        Discipline discipline = new Discipline();
        discipline.setId(5L);
        discipline.setName("Yoga");

        SportClass sportClass = new SportClass();
        sportClass.setId(10L);
        sportClass.setName("Yoga");
        sportClass.setDiscipline(discipline);
        sportClass.setMaxCapacity(10);

        User coach = new User();
        coach.setId(12L);
        coach.setRole(UserRole.COACH);
        coach.setAccountStatus(AccountStatus.ACTIVE);

        Room room = new Room();
        room.setId(11L);
        room.setName("Room 1");
        room.setCapacity(10);

        LocalDate today = LocalDate.now(CENTER_ZONE);
        rule = new ClassScheduleRule();
        rule.setId(1L);
        rule.setSportClass(sportClass);
        rule.setCoach(coach);
        rule.setRoom(room);
        rule.setDayOfWeek(today.plusDays(1).getDayOfWeek());
        rule.setStartTime(LocalTime.of(10, 0));
        rule.setEndTime(LocalTime.of(11, 0));
        rule.setEffectiveFrom(today.minusDays(14));
        rule.setEffectiveUntil(today.plusDays(14));
        rule.setIsActive(true);

        when(ruleRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(rule));
        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(12L)).thenReturn(Optional.of(coach));
        when(roomRepository.findByIdForUpdateAndDeletedAtIsNull(11L)).thenReturn(Optional.of(room));
        when(sportClassRepository.findByIdForUpdateAndDeletedAtIsNull(10L)).thenReturn(Optional.of(sportClass));
    }

    @Test
    void skipsPastDatesWhenGeneratingSessionsAndRejectsFullyPastRange() {
        LocalDate today = LocalDate.now(CENTER_ZONE);

        assertThatThrownBy(() -> service.generateSessions(1L, today.minusDays(10), today.minusDays(1)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("past");

        when(sessionRepository.save(any(ClassSession.class))).thenAnswer(inv -> {
            ClassSession s = inv.getArgument(0);
            s.setId(100L);
            return s;
        });

        var generated = service.generateSessions(1L, today.minusDays(10), today.plusDays(2));
        assertThat(generated).hasSize(1);
        assertThat(generated.get(0).sessionDate()).isEqualTo(today.plusDays(1));
    }
}
