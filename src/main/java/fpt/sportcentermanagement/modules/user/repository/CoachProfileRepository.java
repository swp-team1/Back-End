package fpt.sportcentermanagement.modules.user.repository;

import fpt.sportcentermanagement.modules.user.entity.CoachProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CoachProfileRepository extends JpaRepository<CoachProfile, Long> {

    Optional<CoachProfile> findByUserId(Long userId);
}
