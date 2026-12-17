package fpt.sportcentermanagement.modules.payment.controller;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.config.CorsConfig;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest;
import fpt.sportcentermanagement.modules.payment.service.PaymentService;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.security.JwtService;
import fpt.sportcentermanagement.security.SecurityConfig;
import fpt.sportcentermanagement.security.UserDetailsServiceImpl;
import fpt.sportcentermanagement.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
@Import({SecurityConfig.class, CorsConfig.class})
@ActiveProfiles("test")
class PaymentControllerWebMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private PaymentService paymentService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private UserDetailsServiceImpl userDetailsService;

    @Test
    void br29OnlyReceptionistCanRecordOfflinePaymentManagerIsForbidden() throws Exception {
        RecordOfflinePaymentRequest req = new RecordOfflinePaymentRequest(10L, PaymentMethod.CASH, "br29-key-1");

        mockMvc.perform(post("/api/v1/payments/offline")
                        .with(user(principal(1L, "manager@sportcore.vn", UserRole.MANAGER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verifyNoInteractions(paymentService);

        PaymentResponse paid = new PaymentResponse(
                99L, 10L, 5L, "Monthly",
                new BigDecimal("120000.00"), PaymentMethod.CASH, null, PaymentStatus.PAID,
                null, null, Instant.now(), null, null, Instant.now(), null, false, false
        );
        when(paymentService.recordOfflinePayment(eq(2L), any(RecordOfflinePaymentRequest.class))).thenReturn(paid);

        mockMvc.perform(post("/api/v1/payments/offline")
                        .with(user(principal(2L, "receptionist@sportcore.vn", UserRole.RECEPTIONIST)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PAID"));
    }

    private UserPrincipal principal(Long id, String email, UserRole role) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setPassword("encoded");
        u.setFullName("Test " + role.name());
        u.setRole(role);
        u.setAccountStatus(AccountStatus.ACTIVE);
        return UserPrincipal.from(u);
    }
}
