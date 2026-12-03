package fpt.sportcentermanagement.modules.invoice.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.invoice.dto.InvoiceResponse;
import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import fpt.sportcentermanagement.modules.invoice.repository.InvoiceRepository;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            UserRepository userRepository,
            Clock clock) {
        this.invoiceRepository = invoiceRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional
    public InvoiceResponse issueForPaidPayment(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PAID) {
            throw new BusinessException(HttpStatus.CONFLICT, "An invoice can only be issued for a paid payment");
        }
        Invoice invoice = invoiceRepository.findByPaymentId(payment.getId()).orElseGet(() -> {
            Invoice newInvoice = new Invoice();
            newInvoice.setPayment(payment);
            newInvoice.setInvoiceNumber("INV-" + UUID.randomUUID().toString()
                    .replace("-", "").toUpperCase(Locale.ROOT));
            newInvoice.setTotalAmount(payment.getAmount());
            newInvoice.setIssuedAt(clock.instant());
            return invoiceRepository.save(newInvoice);
        });
        return toResponse(invoice);
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> getInvoicesForMember(Long memberId) {
        User member = findActiveUser(memberId);
        if (member.getRole() != UserRole.MEMBER) {
            throw new ResourceNotFoundException("Member", memberId);
        }
        return invoiceRepository.findByMemberIdOrderByIssuedAtDesc(memberId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(Long actorId, Long invoiceId) {
        User actor = findActiveUser(actorId);
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));
        authorizeInvoiceAccess(actor, invoice);
        return toResponse(invoice);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoiceByPayment(Long actorId, Long paymentId) {
        User actor = findActiveUser(actorId);
        Invoice invoice = invoiceRepository.findByPaymentId(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", "payment " + paymentId));
        authorizeInvoiceAccess(actor, invoice);
        return toResponse(invoice);
    }

    private void authorizeInvoiceAccess(User actor, Invoice invoice) {
        if (actor.getRole() == UserRole.MEMBER) {
            if (!actor.getId().equals(invoice.getPayment().getSubscription().getMember().getId())) {
                throw new BusinessException(HttpStatus.FORBIDDEN, "Members can only view their own invoices");
            }
            return;
        }
        if (actor.getRole() != UserRole.CENTER_MANAGER && actor.getRole() != UserRole.RECEPTIONIST) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "You are not allowed to view this invoice");
        }
    }

    private User findActiveUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Account is not active");
        }
        return user;
    }

    private InvoiceResponse toResponse(Invoice invoice) {
        Payment payment = invoice.getPayment();
        return new InvoiceResponse(
                invoice.getId(),
                payment.getId(),
                invoice.getInvoiceNumber(),
                payment.getSubscription().getId(),
                payment.getSubscription().getMember().getId(),
                invoice.getTotalAmount(),
                invoice.getIssuedAt()
        );
    }
}
