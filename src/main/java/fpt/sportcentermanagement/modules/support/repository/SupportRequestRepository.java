package fpt.sportcentermanagement.modules.support.repository;

import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
import fpt.sportcentermanagement.modules.support.entity.SupportRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SupportRequestRepository extends JpaRepository<SupportRequest, Long> {

    List<SupportRequest> findByMemberId(Long memberId);

    List<SupportRequest> findByStatus(SupportRequestStatus status);

    List<SupportRequest> findByMemberIdOrderByCreatedAtDesc(Long memberId);

    List<SupportRequest> findByStatusOrderByCreatedAtAsc(SupportRequestStatus status);

    Optional<SupportRequest> findByIdAndMemberIdAndDeletedAtIsNull(Long id, Long memberId);
}
