package fpt.sportcentermanagement.modules.auth.repository;

import fpt.sportcentermanagement.common.enums.OtpPurpose;
import fpt.sportcentermanagement.modules.auth.entity.EmailOtpToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface EmailOtpTokenRepository extends JpaRepository<EmailOtpToken, Long> {

    Optional<EmailOtpToken> findTopByEmailIgnoreCaseAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(
            String email,
            OtpPurpose purpose
    );

    boolean existsByEmailIgnoreCaseAndPurposeAndCreatedAtGreaterThanEqual(
            String email,
            OtpPurpose purpose,
            Instant createdAt
    );

    long countByEmailIgnoreCaseAndPurposeAndCreatedAtGreaterThanEqual(
            String email,
            OtpPurpose purpose,
            Instant createdAt
    );

    @Modifying
    @Query("UPDATE EmailOtpToken t SET t.usedAt = :usedAt "
            + "WHERE LOWER(t.email) = LOWER(:email) AND t.purpose = :purpose AND t.usedAt IS NULL")
    int invalidateAllUnused(
            @Param("email") String email,
            @Param("purpose") OtpPurpose purpose,
            @Param("usedAt") Instant usedAt
    );
}
