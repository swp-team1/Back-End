package fpt.sportcentermanagement.modules.payment.controller;

import fpt.sportcentermanagement.modules.payment.dto.SePayWebhookRequest;
import fpt.sportcentermanagement.modules.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping({"/api/sepay", "/api/v1/sepay"})
@Tag(name = "Payments", description = "SePay webhook endpoint")
public class SePayWebhookController {

    private final PaymentService paymentService;

    public SePayWebhookController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/webhook")
    @Operation(summary = "Verify and process a SePay payment webhook (CLI & live compatible)")
    public ResponseEntity<Map<String, Object>> handleWebhook(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody SePayWebhookRequest request) {
        paymentService.processSepayWebhook(request, authorization);
        return ResponseEntity.ok(Map.of("success", true));
    }
}
