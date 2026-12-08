package fpt.sportcentermanagement.modules.payment.dto;

import java.util.Map;

public record PayosWebhookRequest(
        String code,
        String desc,
        Boolean success,
        Map<String, Object> data,
        String signature
) {
}
