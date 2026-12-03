package fpt.sportcentermanagement.modules.user.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.auth.repository.RefreshTokenRepository;
import fpt.sportcentermanagement.modules.user.dto.RegisterMemberRequest;
import fpt.sportcentermanagement.modules.user.dto.UserResponse;
import fpt.sportcentermanagement.modules.user.entity.MemberProfile;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.CoachProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.MemberProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private MemberProfileRepository memberProfileRepository;

    @Mock
    private CoachProfileRepository coachProfileRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private Clock clock;

    @InjectMocks
    private UserService userService;

    @Test
    void registerMemberCreatesMemberAccountAndProfileWithEncodedPassword() {
        RegisterMemberRequest request = new RegisterMemberRequest(
                "Member@Example.com",
                "a-strong-password",
                "  New Member  ",
                "0900000000"
        );
        when(userRepository.existsByEmailIgnoreCase("member@example.com")).thenReturn(false);
        when(passwordEncoder.encode(request.password())).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User savedUser = invocation.getArgument(0);
            savedUser.setId(12L);
            return savedUser;
        });

        UserResponse response = userService.registerMember(request);

        assertEquals(12L, response.id());
        assertEquals("member@example.com", response.email());
        assertEquals("New Member", response.fullName());
        assertEquals(UserRole.MEMBER, response.role());
        assertEquals(AccountStatus.ACTIVE, response.accountStatus());

        ArgumentCaptor<MemberProfile> profileCaptor = ArgumentCaptor.forClass(MemberProfile.class);
        verify(memberProfileRepository).save(profileCaptor.capture());
        assertEquals(12L, profileCaptor.getValue().getUser().getId());
        verify(passwordEncoder).encode(request.password());
    }

    @Test
    void registerMemberRejectsDuplicateEmail() {
        RegisterMemberRequest request = new RegisterMemberRequest(
                "member@example.com",
                "a-strong-password",
                "Member",
                null
        );
        when(userRepository.existsByEmailIgnoreCase("member@example.com")).thenReturn(true);

        assertThrows(BusinessException.class, () -> userService.registerMember(request));

        verify(userRepository, never()).save(any(User.class));
        verify(memberProfileRepository, never()).save(any(MemberProfile.class));
    }
}
