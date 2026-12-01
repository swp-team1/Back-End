package fpt.sportcentermanagement.modules.user.repository;

import fpt.sportcentermanagement.modules.user.entity.MemberProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MemberProfileRepository extends JpaRepository<MemberProfile, Long> {

    Optional<MemberProfile> findByUserId(Long userId);
}
