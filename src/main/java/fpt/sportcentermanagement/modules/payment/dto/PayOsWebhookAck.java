package fpt.sportcentermanagement.modules.payment.dto;

import java.util.Map;

public record PayOsWebhookAck(
        String code,
        String desc,
        boolean success,
        Map<String, Object> data
) {
    public static PayOsWebhookAck acknowledged() {
        return new PayOsWebhookAck("00", "success", true, Map.of());
    }
}
