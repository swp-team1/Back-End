package fpt.sportcentermanagement.modules.ai.repository;

import fpt.sportcentermanagement.modules.ai.entity.AIConversation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AIConversationRepository extends JpaRepository<AIConversation, Long> {

    List<AIConversation> findByMemberIdOrderByUpdatedAtDesc(Long memberId);

    Optional<AIConversation> findByIdAndMemberId(Long id, Long memberId);
}
