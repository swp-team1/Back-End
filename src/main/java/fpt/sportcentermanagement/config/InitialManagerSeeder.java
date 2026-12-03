package fpt.sportcentermanagement.config;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Component
@ConditionalOnProperty(name = "app.bootstrap-manager.enabled", havingValue = "true")
public class InitialManagerSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;
    private final String fullName;

    public InitialManagerSeeder(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap-manager.email:}") String email,
            @Value("${app.bootstrap-manager.password:}") String password,
            @Value("${app.bootstrap-manager.full-name:}") String fullName) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
        this.fullName = fullName;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        if (userRepository.existsByRole(UserRole.CENTER_MANAGER)) {
            return;
        }
        if (email.isBlank() || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72 || fullName.isBlank()) {
            throw new IllegalStateException(
                    "Bootstrap manager requires an email, a password of 12-72 UTF-8 bytes, and a full name"
            );
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalStateException("Bootstrap manager email is already assigned to another role");
        }

        User manager = new User();
        manager.setEmail(normalizedEmail);
        manager.setPassword(passwordEncoder.encode(password));
        manager.setFullName(fullName.trim());
        manager.setRole(UserRole.CENTER_MANAGER);
        manager.setAccountStatus(AccountStatus.ACTIVE);
        userRepository.save(manager);
    }
}
