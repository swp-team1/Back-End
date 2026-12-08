package fpt.sportcentermanagement.security;

import fpt.sportcentermanagement.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Spring Security stateless JWT configuration with profile-aware Swagger exposure.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] AUTH_PUBLIC_PATHS = {
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password",
            "/api/v1/auth/otp/send",
            "/api/v1/auth/otp/verify"
    };

    private static final String[] ACTUATOR_PUBLIC_PATHS = {
            "/actuator/health",
            "/actuator/health/**",
            "/actuator/info"
    };

    private static final String[] PAYMENT_WEBHOOK_PATHS = {
            "/api/v1/payments/payos/webhook"
    };

    private static final String[] VNPAY_CALLBACK_PATHS = {
            "/api/v1/payments/vnpay/ipn",
            "/api/v1/payments/vnpay/return"
    };

    private static final String[] SWAGGER_DEV_PATHS = {
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs/**"
    };

    private final CorsConfigurationSource corsConfigurationSource;
    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<JwtService> jwtServiceProvider;
    private final ObjectProvider<UserDetailsServiceImpl> userDetailsServiceProvider;

    public SecurityConfig(
            CorsConfigurationSource corsConfigurationSource,
            Environment environment,
            ObjectMapper objectMapper,
            ObjectProvider<JwtService> jwtServiceProvider,
            ObjectProvider<UserDetailsServiceImpl> userDetailsServiceProvider) {
        this.corsConfigurationSource = corsConfigurationSource;
        this.environment = environment;
        this.objectMapper = objectMapper;
        this.jwtServiceProvider = jwtServiceProvider;
        this.userDetailsServiceProvider = userDetailsServiceProvider;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        boolean isDevProfile = environment.acceptsProfiles(Profiles.of("dev"));

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                writeErrorResponse(response, HttpStatus.UNAUTHORIZED, "Authentication required"))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeErrorResponse(response, HttpStatus.FORBIDDEN, "Access denied")))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(AUTH_PUBLIC_PATHS).permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/membership-packages").permitAll();
                    auth.requestMatchers(HttpMethod.POST, PAYMENT_WEBHOOK_PATHS).permitAll();
                    auth.requestMatchers(HttpMethod.GET, VNPAY_CALLBACK_PATHS).permitAll();
                    auth.requestMatchers(ACTUATOR_PUBLIC_PATHS).permitAll();
                    if (isDevProfile) {
                        auth.requestMatchers(SWAGGER_DEV_PATHS).permitAll();
                    }
                    auth.anyRequest().authenticated();
                });

        JwtService jwtService = jwtServiceProvider.getIfAvailable();
        UserDetailsServiceImpl userDetailsService = userDetailsServiceProvider.getIfAvailable();
        if (jwtService != null && userDetailsService != null) {
            http.addFilterBefore(
                    new JwtAuthenticationFilter(jwtService, userDetailsService),
                    UsernamePasswordAuthenticationFilter.class
            );
        }

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    private void writeErrorResponse(HttpServletResponse response, HttpStatus status, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiResponse<Void> body = ApiResponse.error(status.value(), message);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
