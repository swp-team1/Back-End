package fpt.sportcentermanagement.modules.payment.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.sepay")
public class SePayProperties {

    private String qrBaseUrl = "https://qr.sepay.vn/img";
    private String bankCode = "";
    private String accountNumber = "";
    private String accountName = "";
    private String template = "compact";
    private String codePrefix = "DH";
    private String webhookApiKey = "";
    private boolean allowUnsignedWebhook = false;
}
