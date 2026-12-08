package fpt.sportcentermanagement.modules.ai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class AIClientConfiguration {

    @Bean
    public RestClient.Builder aiRestClientBuilder() {
        return RestClient.builder();
    }
}
