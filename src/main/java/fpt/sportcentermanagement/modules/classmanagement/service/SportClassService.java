package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassResponse;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import fpt.sportcentermanagement.modules.discipline.repository.DisciplineRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.time.ZoneId;

@Service
public class SportClassService {

    private final SportClassRepository sportClassRepository;
    private final DisciplineRepository disciplineRepository;
    private final ClassSessionRepository sessionRepository;
    private final ClassBookingRepository bookingRepository;
    private final ZoneId centerZone;

    public SportClassService(
            SportClassRepository sportClassRepository,
            DisciplineRepository disciplineRepository,
            ClassSessionRepository sessionRepository,
            ClassBookingRepository bookingRepository,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.sportClassRepository = sportClassRepository;
        this.disciplineRepository = disciplineRepository;
        this.sessionRepository = sessionRepository;
        this.bookingRepository = bookingRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional(readOnly = true)
    public List<SportClassResponse> list(Long disciplineId, boolean activeOnly) {
        List<SportClass> classes;
        if (disciplineId != null) {
            classes = activeOnly
                    ? sportClassRepository.findByDisciplineIdAndIsActiveTrueAndDeletedAtIsNullOrderByNameAsc(disciplineId)
                    : sportClassRepository.findByDisciplineIdAndDeletedAtIsNullOrderByNameAsc(disciplineId);
        } else {
            classes = activeOnly
                    ? sportClassRepository.findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc()
                    : sportClassRepository.findByDeletedAtIsNullOrderByNameAsc();
        }
        return classes.stream().map(SportClassResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public SportClassResponse get(Long id) {
        return SportClassResponse.from(findActive(id));
    }

    @Transactional
    public SportClassResponse create(SportClassRequest request) {
        Discipline discipline = disciplineRepository.findByIdAndDeletedAtIsNull(request.disciplineId())
                .filter(d -> Boolean.TRUE.equals(d.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active discipline not found"));

        SportClass sportClass = new SportClass();
        sportClass.setName(request.name().trim());
        sportClass.setDescription(trimToNull(request.description()));
        sportClass.setDiscipline(discipline);
        sportClass.setMaxCapacity(request.maxCapacity());
        sportClass.setIsActive(request.isActive() != null ? request.isActive() : Boolean.TRUE);
        return SportClassResponse.from(sportClassRepository.save(sportClass));
    }

    @Transactional
    public SportClassResponse update(Long id, SportClassRequest request) {
        SportClass sportClass = sportClassRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sport class", id));
        Discipline discipline = disciplineRepository.findByIdAndDeletedAtIsNull(request.disciplineId())
                .filter(d -> Boolean.TRUE.equals(d.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active discipline not found"));

        if (request.maxCapacity() < sportClass.getMaxCapacity()) {
            applyReducedCapacityToUpcomingSessions(sportClass, request.maxCapacity());
        }
        sportClass.setName(request.name().trim());
        sportClass.setDescription(trimToNull(request.description()));
        sportClass.setDiscipline(discipline);
        sportClass.setMaxCapacity(request.maxCapacity());
        if (request.isActive() != null) {
            sportClass.setIsActive(request.isActive());
        }
        return SportClassResponse.from(sportClassRepository.save(sportClass));
    }

    private void applyReducedCapacityToUpcomingSessions(SportClass sportClass, int newMaxCapacity) {
        LocalDateTime now = LocalDateTime.now(centerZone);
        List<ClassSession> upcomingSessions = sessionRepository.findUpcomingSessionsForSportClassForUpdate(
                sportClass.getId(),
                ClassSessionStatus.SCHEDULED,
                LocalDate.now(centerZone)
        );
        for (ClassSession session : upcomingSessions) {
            if (!LocalDateTime.of(session.getSessionDate(), session.getStartTime()).isAfter(now)) {
                continue;
            }
            int allowedCapacity = Math.min(newMaxCapacity, session.getRoom().getCapacity());
            long confirmedBookings = bookingRepository.countByClassSessionIdAndStatusAndDeletedAtIsNull(
                    session.getId(),
                    BookingStatus.CONFIRMED
            );
            if (confirmedBookings > allowedCapacity) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "Cannot reduce class capacity to " + newMaxCapacity + "; upcoming session "
                                + session.getId() + " has " + confirmedBookings + " confirmed bookings"
                );
            }
            if (session.getCapacity() > allowedCapacity
                    || session.getCurrentBookings() != confirmedBookings) {
                session.setCapacity(Math.min(session.getCapacity(), allowedCapacity));
                session.setCurrentBookings(Math.toIntExact(confirmedBookings));
                sessionRepository.save(session);
            }
        }
    }

    @Transactional
    public void delete(Long id) {
        SportClass sportClass = sportClassRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sport class", id));
        LocalDateTime now = LocalDateTime.now(centerZone);
        List<ClassSession> upcomingSessions = sessionRepository.findUpcomingSessionsForSportClassForUpdate(
                id,
                ClassSessionStatus.SCHEDULED,
                now.toLocalDate()
        );
        for (ClassSession session : upcomingSessions) {
            if (LocalDateTime.of(session.getSessionDate(), session.getStartTime()).isAfter(now)) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "Cannot delete sport class with upcoming scheduled session " + session.getId()
                );
            }
        }
        sportClass.setIsActive(Boolean.FALSE);
        sportClass.softDelete(Instant.now());
        sportClassRepository.save(sportClass);
    }

    private SportClass findActive(Long id) {
        return sportClassRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sport class", id));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
