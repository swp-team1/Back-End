package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface ClassSessionRepository extends JpaRepository<ClassSession, Long>, JpaSpecificationExecutor<ClassSession> {

    List<ClassSession> findBySessionDateBetween(LocalDate startDate, LocalDate endDate);

    @EntityGraph(attributePaths = {"sportClass", "sportClass.discipline", "coach", "substituteCoach", "room", "scheduleRule"})
    List<ClassSession> findBySessionDateBetweenAndDeletedAtIsNullOrderBySessionDateAscStartTimeAsc(
            LocalDate startDate, LocalDate endDate
    );

    List<ClassSession> findByScheduleRuleId(Long scheduleRuleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select classSession from ClassSession classSession "
            + "where classSession.id = :id and classSession.deletedAt is null")
    Optional<ClassSession> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"sportClass", "sportClass.discipline", "coach", "substituteCoach", "room", "scheduleRule"})
    Optional<ClassSession> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select session from ClassSession session
            where session.sportClass.id = :sportClassId
              and session.status = :status
              and session.deletedAt is null
              and session.sessionDate >= :fromDate
            order by session.sessionDate, session.startTime, session.id
            """)
    List<ClassSession> findUpcomingSessionsForSportClassForUpdate(
            @Param("sportClassId") Long sportClassId,
            @Param("status") ClassSessionStatus status,
            @Param("fromDate") LocalDate fromDate
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select session from ClassSession session
            where session.room.id = :roomId
              and session.status = :status
              and session.deletedAt is null
              and session.sessionDate >= :fromDate
            order by session.sessionDate, session.startTime, session.id
            """)
    List<ClassSession> findUpcomingSessionsForRoomForUpdate(
            @Param("roomId") Long roomId,
            @Param("status") ClassSessionStatus status,
            @Param("fromDate") LocalDate fromDate
    );

    @Query("""
            select session.id from ClassSession session
            where session.scheduleRule.id = :ruleId
              and session.status = :status
              and session.deletedAt is null
              and session.sessionDate >= :fromDate
            order by session.sessionDate, session.startTime, session.id
            """)
    List<Long> findUpcomingSessionIdsByScheduleRule(
            @Param("ruleId") Long ruleId,
            @Param("status") ClassSessionStatus status,
            @Param("fromDate") LocalDate fromDate
    );

    boolean existsBySportClassIdAndSessionDateAndStartTimeAndDeletedAtIsNull(
            Long sportClassId, LocalDate sessionDate, LocalTime startTime
    );

    boolean existsBySportClassIdAndSessionDateAndStartTimeAndDeletedAtIsNullAndIdNot(
            Long sportClassId, LocalDate sessionDate, LocalTime startTime, Long id
    );

    @Query("""
            select count(s) > 0 from ClassSession s
            where s.deletedAt is null
              and s.status <> :cancelledStatus
              and s.room.id = :roomId
              and s.sessionDate = :sessionDate
              and s.startTime < :endTime
              and s.endTime > :startTime
              and (:excludeId is null or s.id <> :excludeId)
            """)
    boolean existsRoomOverlap(
            @Param("roomId") Long roomId,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludeId") Long excludeId,
            @Param("cancelledStatus") ClassSessionStatus cancelledStatus
    );

    @Query("""
            select count(s) > 0 from ClassSession s
            where s.deletedAt is null
              and s.status <> :cancelledStatus
              and (s.coach.id = :coachId or s.substituteCoach.id = :coachId)
              and s.sessionDate = :sessionDate
              and s.startTime < :endTime
              and s.endTime > :startTime
              and (:excludeId is null or s.id <> :excludeId)
            """)
    boolean existsCoachOverlap(
            @Param("coachId") Long coachId,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludeId") Long excludeId,
            @Param("cancelledStatus") ClassSessionStatus cancelledStatus
    );

    @Query("""
            select case when count(session) > 0 then true else false end
            from ClassSession session
            where session.sportClass.id = :sportClassId
              and session.deletedAt is null
              and (session.coach.id = :coachId or session.substituteCoach.id = :coachId)
            """)
    boolean hasCoachForSportClass(
            @Param("sportClassId") Long sportClassId,
            @Param("coachId") Long coachId
    );

    @Query("""
            select s from ClassSession s
            where s.deletedAt is null
              and s.status <> :cancelledStatus
              and (s.coach.id = :coachId or s.substituteCoach.id = :coachId)
              and s.sessionDate = :sessionDate
            """)
    List<ClassSession> findActiveByCoachAndDate(
            @Param("coachId") Long coachId,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("cancelledStatus") ClassSessionStatus cancelledStatus
    );

    @Query("""
            select s from ClassSession s
            join fetch s.sportClass sc
            where s.deletedAt is null
              and s.status <> :cancelledStatus
              and s.sessionDate >= :startDate
              and s.sessionDate <= :endDate
            """)
    List<ClassSession> findNonCancelledWithClassInDateRange(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("cancelledStatus") ClassSessionStatus cancelledStatus
    );
}
