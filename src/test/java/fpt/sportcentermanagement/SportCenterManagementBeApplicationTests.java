package fpt.sportcentermanagement;

import fpt.sportcentermanagement.common.exception.GlobalExceptionHandler;
import io.swagger.v3.oas.models.OpenAPI;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class SportCenterManagementBeApplicationTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void contextLoadsAndRegistersFoundationInfrastructure() {
        assertThat(applicationContext.getBean(SecurityFilterChain.class)).isNotNull();
        assertThat(applicationContext.getBean(CorsConfigurationSource.class)).isNotNull();
        assertThat(applicationContext.getBean(OpenAPI.class)).isNotNull();
        assertThat(applicationContext.getBean(GlobalExceptionHandler.class)).isNotNull();
        assertThat(applicationContext.getBean(EntityManagerFactory.class)).isNotNull();
        assertThat(applicationContext.getBean(PlatformTransactionManager.class)).isNotNull();
    }
}
