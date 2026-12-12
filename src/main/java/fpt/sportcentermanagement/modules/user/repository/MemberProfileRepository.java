package fpt.sportcentermanagement.modules.user.repository;

import fpt.sportcentermanagement.modules.user.entity.MemberProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.Collection;
import java.util.List;

public interface MemberProfileRepository extends JpaRepository<MemberProfile, Long> {

    Optional<MemberProfile> findByUserId(Long userId);

    List<MemberProfile> findByUserIdIn(Collection<Long> userIds);
}
