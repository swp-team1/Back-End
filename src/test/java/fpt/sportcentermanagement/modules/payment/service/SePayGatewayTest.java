package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.payment.config.SePayProperties;
import fpt.sportcentermanagement.modules.payment.dto.SePayWebhookRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SePayGatewayTest {

    @Test
    void buildCheckoutQrUrlEncodesBankAccountAmountAndOrderCode() {
        SePayProperties props = new SePayProperties();
        props.setBankCode("MBBank");
        props.setAccountNumber("0123456789");
        props.setCodePrefix("DH");
        props.setTemplate("compact");

        SePayGateway gateway = new SePayGateway(props);

        String url = gateway.buildCheckoutQrUrl(1005L, new BigDecimal("500000.00"));

        assertThat(url).isEqualTo(
                "https://qr.sepay.vn/img?acc=0123456789&bank=MBBank&amount=500000&des=DH1005&template=compact"
        );
        assertThat(gateway.paymentCodeFor(1005L)).isEqualTo("DH1005");
    }

    @Test
    void buildCheckoutQrUrlFailsWhenNotConfigured() {
        SePayGateway gateway = new SePayGateway(new SePayProperties());

        assertThatThrownBy(() -> gateway.buildCheckoutQrUrl(1L, new BigDecimal("100000.00")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void verifyWebhookChecksApikeyHeaderAndUnsignedPolicy() {
        SePayProperties props = new SePayProperties();
        props.setWebhookApiKey("secret-key-123");
        SePayGateway securedGateway = new SePayGateway(props);

        assertThat(securedGateway.verifyWebhook("Apikey secret-key-123")).isTrue();
        assertThat(securedGateway.verifyWebhook("apikey secret-key-123")).isTrue();
        assertThat(securedGateway.verifyWebhook("Bearer secret-key-123")).isFalse();
        assertThat(securedGateway.verifyWebhook("Apikey wrong-key")).isFalse();
        assertThat(securedGateway.verifyWebhook(null)).isFalse();

        SePayProperties prodDefaultProps = new SePayProperties();
        assertThat(new SePayGateway(prodDefaultProps).verifyWebhook(null)).isFalse();

        SePayProperties devProps = new SePayProperties();
        devProps.setAllowUnsignedWebhook(true);
        assertThat(new SePayGateway(devProps).verifyWebhook(null)).isTrue();
    }

    @Test
    void extractPaymentIdParsesCodeOrContentWithoutPartialMatches() {
        SePayProperties props = new SePayProperties();
        props.setCodePrefix("DH");
        SePayGateway gateway = new SePayGateway(props);

        SePayWebhookRequest fromCode = new SePayWebhookRequest(
                1L, "MBBank", null, "0123", "DH1005", "Other", "in",
                new BigDecimal("50000"), null, null, "REF1", null
        );
        SePayWebhookRequest fromContent = new SePayWebhookRequest(
                2L, "MBBank", null, "0123", null, "Thanh toan dh2048 tai quai", "in",
                new BigDecimal("50000"), null, null, "REF2", null
        );
        SePayWebhookRequest falsePositive = new SePayWebhookRequest(
                3L, "MBBank", null, "0123", null, "Chuyen khoan XDH999Y", "in",
                new BigDecimal("50000"), null, null, "REF3", null
        );

        assertThat(gateway.extractPaymentId(fromCode)).contains(1005L);
        assertThat(gateway.extractPaymentId(fromContent)).contains(2048L);
        assertThat(gateway.extractPaymentId(falsePositive)).isEmpty();
        assertThat(gateway.resolveBankReference(fromCode)).isEqualTo("REF1");
    }
}
