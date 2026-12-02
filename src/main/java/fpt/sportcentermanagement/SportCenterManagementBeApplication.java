package fpt.sportcentermanagement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SportCenterManagementBeApplication {

    public static void main(String[] args) {
        SpringApplication.run(SportCenterManagementBeApplication.class, args);
    }

}
