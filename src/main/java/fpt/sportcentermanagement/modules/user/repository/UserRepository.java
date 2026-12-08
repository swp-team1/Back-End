package fpt.sportcentermanagement.modules.user.repository;

import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByIdAndDeletedAtIsNull(Long id);

    boolean existsByEmailIgnoreCase(String email);

    long countByRoleAndAccountStatusAndDeletedAtIsNull(UserRole role, AccountStatus accountStatus);
}
