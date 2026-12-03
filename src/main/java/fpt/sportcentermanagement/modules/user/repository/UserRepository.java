package fpt.sportcentermanagement.modules.user.repository;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.user.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(UserRole role);

    long countByRoleAndAccountStatus(UserRole role, AccountStatus accountStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select u from User u
            where (:role is null or u.role = :role)
              and (:searchTerm is null
                   or lower(u.fullName) like lower(concat('%', :searchTerm, '%'))
                   or lower(u.email) like lower(concat('%', :searchTerm, '%')))
            """)
    Page<User> search(
            @Param("searchTerm") String searchTerm,
            @Param("role") UserRole role,
            Pageable pageable
    );
}
