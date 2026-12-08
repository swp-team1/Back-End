package fpt.sportcentermanagement.modules.invoice.service;

import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.invoice.dto.InvoiceResponse;
import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import fpt.sportcentermanagement.modules.invoice.repository.InvoiceRepository;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;

    public InvoiceService(InvoiceRepository invoiceRepository, PaymentRepository paymentRepository) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
    }

    @Transactional
    public InvoiceResponse issueForPaidPayment(fpt.sportcentermanagement.modules.payment.entity.Payment payment) {
        if (payment.getStatus() != PaymentStatus.PAID) {
            throw new BusinessException(HttpStatus.CONFLICT, "An invoice can only be issued for a paid payment");
        }
        return invoiceRepository.findByPaymentId(payment.getId())
                .map(InvoiceResponse::from)
                .orElseGet(() -> {
                    Invoice invoice = new Invoice();
                    invoice.setPayment(payment);
                    invoice.setInvoiceNumber("INV-" + String.format("%012d", payment.getId()));
                    invoice.setTotalAmount(payment.getAmount());
                    invoice.setIssuedAt(Instant.now());
                    return InvoiceResponse.from(invoiceRepository.save(invoice));
                });
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> listForMember(Long memberId) {
        return invoiceRepository.findByPaymentSubscriptionMemberIdOrderByIssuedAtDesc(memberId)
                .stream()
                .map(InvoiceResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getForPayment(Long memberId, Long paymentId) {
        var payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        if (!payment.getSubscription().getMember().getId().equals(memberId)) {
            throw new ResourceNotFoundException("Invoice", paymentId);
        }
        return invoiceRepository.findByPaymentId(paymentId)
                .map(InvoiceResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", paymentId));
    }
}
