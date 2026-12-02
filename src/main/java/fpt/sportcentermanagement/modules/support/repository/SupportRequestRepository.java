package fpt.sportcentermanagement.modules.support.repository;

import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
import fpt.sportcentermanagement.modules.support.entity.SupportRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupportRequestRepository extends JpaRepository<SupportRequest, Long> {

    List<SupportRequest> findByMemberId(Long memberId);

    List<SupportRequest> findByStatus(SupportRequestStatus status);
}
