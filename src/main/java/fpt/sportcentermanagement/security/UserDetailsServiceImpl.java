package fpt.sportcentermanagement.security;

import fpt.sportcentermanagement.common.util.EmailUtils;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads active non-deleted users for Spring Security authentication and JWT validation.
 */
@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository userRepository;

    public UserDetailsServiceImpl(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserPrincipal loadUserByUsername(String username) throws UsernameNotFoundException {
        String normalizedEmail = EmailUtils.normalize(username);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> new UsernameNotFoundException("User account not found"));
        return UserPrincipal.from(user);
    }
}
