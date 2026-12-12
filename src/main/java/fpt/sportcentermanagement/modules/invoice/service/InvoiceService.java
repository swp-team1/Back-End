package fpt.sportcentermanagement.modules.invoice.service;

import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.invoice.dto.InvoiceResponse;
import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import fpt.sportcentermanagement.modules.invoice.repository.InvoiceRepository;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final InvoicePdfService invoicePdfService;

    public InvoiceService(InvoiceRepository invoiceRepository, PaymentRepository paymentRepository) {
        this(invoiceRepository, paymentRepository, new InvoicePdfService());
    }

    @Autowired
    public InvoiceService(
            InvoiceRepository invoiceRepository,
            PaymentRepository paymentRepository,
            InvoicePdfService invoicePdfService) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.invoicePdfService = invoicePdfService;
    }

    @Transactional
    public InvoiceResponse issueForPaidPayment(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PAID) {
            throw new BusinessException(HttpStatus.CONFLICT, "An invoice can only be issued for a paid payment");
        }
        return invoiceRepository.findByPaymentId(payment.getId())
                .map(InvoiceResponse::from)
                .orElseGet(() -> {
                    Invoice invoice = new Invoice();
                    invoice.setPayment(payment);
                    invoice.setInvoiceNumber("INV-" + String.format("%012d", payment.getId()));
                    invoice.setMembershipPackageName(payment.getSubscription().getMembershipPackage().getName());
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
    public List<InvoiceResponse> listAll(Long memberId) {
        List<Invoice> invoices = memberId != null
                ? invoiceRepository.findByPaymentSubscriptionMemberIdOrderByIssuedAtDesc(memberId)
                : invoiceRepository.findAllByOrderByIssuedAtDesc();
        return invoices.stream().map(InvoiceResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getForPayment(Long memberId, Long paymentId) {
        return getForPayment(memberId, UserRole.MEMBER, paymentId);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getForPayment(Long actorId, UserRole role, Long paymentId) {
        var payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        if (!isStaff(role) && !payment.getSubscription().getMember().getId().equals(actorId)) {
            throw new ResourceNotFoundException("Invoice", paymentId);
        }
        return invoiceRepository.findByPaymentId(paymentId)
                .map(InvoiceResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", paymentId));
    }

    @Transactional(readOnly = true)
    public InvoiceExport exportPdfByInvoiceId(Long actorId, UserRole role, Long invoiceId) {
        Invoice invoice = invoiceRepository.findDetailedById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));
        assertCanAccess(invoice, actorId, role, invoiceId);
        return new InvoiceExport(invoice.getInvoiceNumber(), invoicePdfService.exportInvoicePdf(invoice));
    }

    @Transactional(readOnly = true)
    public InvoiceExport exportPdfByPaymentId(Long actorId, UserRole role, Long paymentId) {
        Invoice invoice = invoiceRepository.findByPaymentId(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", paymentId));
        assertCanAccess(invoice, actorId, role, paymentId);
        return new InvoiceExport(invoice.getInvoiceNumber(), invoicePdfService.exportInvoicePdf(invoice));
    }

    private void assertCanAccess(Invoice invoice, Long actorId, UserRole role, Long resourceId) {
        if (!isStaff(role) && !invoice.getPayment().getSubscription().getMember().getId().equals(actorId)) {
            throw new ResourceNotFoundException("Invoice", resourceId);
        }
    }

    private boolean isStaff(UserRole role) {
        return role == UserRole.MANAGER || role == UserRole.RECEPTIONIST;
    }

    public record InvoiceExport(String invoiceNumber, byte[] pdfBytes) {
    }
}
