package fpt.sportcentermanagement.modules.facility.repository;

import fpt.sportcentermanagement.modules.facility.entity.Room;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findByIsActiveTrue();

    List<Room> findByDeletedAtIsNullOrderByNameAsc();

    List<Room> findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    Optional<Room> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r where r.id = :id and r.deletedAt is null")
    Optional<Room> findByIdForUpdateAndDeletedAtIsNull(@Param("id") Long id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
