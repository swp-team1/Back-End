package fpt.sportcentermanagement.modules.auth.repository;

import fpt.sportcentermanagement.modules.auth.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("UPDATE PasswordResetToken pt SET pt.usedAt = :usedAt WHERE pt.user.id = :userId AND pt.usedAt IS NULL")
    int markAllUnusedAsUsedByUserId(@Param("userId") Long userId, @Param("usedAt") Instant usedAt);
}
