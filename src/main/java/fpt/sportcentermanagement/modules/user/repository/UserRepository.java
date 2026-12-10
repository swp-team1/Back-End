package fpt.sportcentermanagement.modules.user.repository;

import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id and u.deletedAt is null")
    Optional<User> findByIdForUpdateAndDeletedAtIsNull(@Param("id") Long id);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByRoleAndAccountStatusAndDeletedAtIsNull(UserRole role, AccountStatus accountStatus);

    long countByRoleAndAccountStatusAndDeletedAtIsNull(UserRole role, AccountStatus accountStatus);

    @Query("""
            select u.createdAt from User u
            where u.role = :role
              and u.deletedAt is null
              and u.createdAt >= :from
              and u.createdAt < :through
            """)
    List<Instant> findCreatedAtByRoleInRange(
            @Param("role") UserRole role,
            @Param("from") Instant from,
            @Param("through") Instant through
    );
}
