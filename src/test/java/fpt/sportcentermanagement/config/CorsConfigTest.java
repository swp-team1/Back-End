package fpt.sportcentermanagement.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.assertj.core.api.Assertions.assertThat;

class CorsConfigTest {

    @Test
    void exposesContentDispositionAndAuthorizationHeaders() {
        CorsConfigurationSource source = new CorsConfig("http://localhost:5173").corsConfigurationSource();
        CorsConfiguration config = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/payments/export"));

        assertThat(config).isNotNull();
        assertThat(config.getExposedHeaders()).contains("Authorization", "Content-Disposition");
    }
}
