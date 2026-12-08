package fpt.sportcentermanagement.modules.facility.repository;

import fpt.sportcentermanagement.modules.facility.entity.Room;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findByIsActiveTrue();

    List<Room> findByDeletedAtIsNullOrderByNameAsc();

    List<Room> findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    Optional<Room> findByIdAndDeletedAtIsNull(Long id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
