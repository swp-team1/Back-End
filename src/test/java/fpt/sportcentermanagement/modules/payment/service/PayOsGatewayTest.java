package fpt.sportcentermanagement.modules.payment.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
class PayOsGatewayTest {

    private static final String CHECKSUM_KEY =
            "1a54716c8f0efb2744fb28b6e38b25da7f67a925d98bc1c18bd8faaecadd7675";
    private static final String WEBHOOK_SIGNATURE =
            "412e915d2871504ed31be63c8f62a149a4410d34c4c42affc9006ef9917eaa03";

    @Mock
    private ObjectMapper objectMapper;

    private PayOsGateway payOsGateway;

    @BeforeEach
    void setUp() {
        payOsGateway = new PayOsGateway(
                objectMapper,
                "https://api-merchant.payos.vn",
                "test-client",
                "test-api-key",
                CHECKSUM_KEY,
                "https://frontend.example/payment/return",
                "https://frontend.example/payment/cancel"
        );
    }

    @Test
    void verifiesOfficialPayOsWebhookSignature() {
        assertTrue(payOsGateway.verifyWebhookSignature(sampleWebhookData(), WEBHOOK_SIGNATURE));
    }

    @Test
    void rejectsWebhookWhenSignedAmountWasChanged() {
        Map<String, Object> data = new HashMap<>(sampleWebhookData());
        data.put("amount", 3001);

        assertFalse(payOsGateway.verifyWebhookSignature(data, WEBHOOK_SIGNATURE));
    }

    private Map<String, Object> sampleWebhookData() {
        return Map.ofEntries(
                Map.entry("orderCode", 123),
                Map.entry("amount", 3000),
                Map.entry("description", "VQRIO123"),
                Map.entry("accountNumber", "12345678"),
                Map.entry("reference", "TF230204212323"),
                Map.entry("transactionDateTime", "2023-02-04 18:25:00"),
                Map.entry("currency", "VND"),
                Map.entry("paymentLinkId", "124c33293c43417ab7879e14c8d9eb18"),
                Map.entry("code", "00"),
                Map.entry("desc", "Thành công"),
                Map.entry("counterAccountBankId", ""),
                Map.entry("counterAccountBankName", ""),
                Map.entry("counterAccountName", ""),
                Map.entry("counterAccountNumber", ""),
                Map.entry("virtualAccountName", ""),
                Map.entry("virtualAccountNumber", "")
        );
    }
}
