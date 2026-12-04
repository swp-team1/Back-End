package fpt.sportcentermanagement.modules.facility.repository;

import fpt.sportcentermanagement.modules.facility.entity.Room;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findByIsActiveTrue();
}
