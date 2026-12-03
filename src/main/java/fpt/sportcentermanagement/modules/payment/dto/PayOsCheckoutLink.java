package fpt.sportcentermanagement.modules.payment.dto;

public record PayOsCheckoutLink(
        String paymentLinkId,
        String checkoutUrl
) {
}
