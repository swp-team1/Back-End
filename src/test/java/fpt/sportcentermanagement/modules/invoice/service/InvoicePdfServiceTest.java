package fpt.sportcentermanagement.modules.invoice.service;

import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.user.entity.User;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class InvoicePdfServiceTest {

    private final InvoicePdfService invoicePdfService = new InvoicePdfService();

    @Test
    void liberationSansFontSupportsAllVietnameseDiacriticsAndExportsReadablePdf() throws Exception {
        String vietnameseSample = "Nguyễn Văn Ánh - Gói Tập Thể Hình Đẳng Cấp Ưu Đãi Ố Ồ Ổ Ỗ Ộ Ớ Ờ Ở Ỡ Ợ Ứ Ừ Ử Ữ Ự Đ đ";
        BaseFont font = BaseFont.createFont("font-fallback/LiberationSans-Regular.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
        for (int i = 0; i < vietnameseSample.length(); i++) {
            char ch = vietnameseSample.charAt(i);
            assertThat(font.charExists(ch))
                    .as("Unicode character '%s' (U+%04X) should exist in bundled PDF font", ch, (int) ch)
                    .isTrue();
        }

        User member = new User();
        member.setFullName("Nguyễn Thị Ánh Tuyết");
        member.setEmail("tuyet@example.com");

        MembershipPackage pkg = new MembershipPackage();
        pkg.setName("Gói Tập Thể Hình Đặc Biệt Ưu Đãi");

        MemberSubscription sub = new MemberSubscription();
        sub.setId(10L);
        sub.setMember(member);
        sub.setMembershipPackage(pkg);
        sub.setStartDate(LocalDate.of(2026, 12, 1));
        sub.setEndDate(LocalDate.of(2026, 12, 31));
        sub.setSessionLimitAtPurchase(5);

        Payment payment = new Payment();
        payment.setId(99L);
        payment.setSubscription(sub);
        payment.setMethod(PaymentMethod.ONLINE);
        payment.setProvider(PaymentProvider.PAYOS);
        payment.setStatus(PaymentStatus.PAID);
        payment.setTransactionReference("payos-link-99");
        payment.setPaidAt(Instant.parse("2026-12-09T10:00:00Z"));
        payment.setAmount(new BigDecimal("500000.00"));

        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber("INV-000000000099");
        invoice.setMembershipPackageName(pkg.getName());
        invoice.setIssuedAt(Instant.parse("2026-12-09T10:00:01Z"));
        invoice.setTotalAmount(new BigDecimal("500000.00"));
        invoice.setPayment(payment);

        byte[] pdfBytes = invoicePdfService.exportInvoicePdf(invoice);
        assertThat(new String(pdfBytes, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");

        try (PdfReader reader = new PdfReader(pdfBytes)) {
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(text).contains("Nguyễn Thị Ánh Tuyết");
            assertThat(text).contains("Gói Tập Thể Hình Đặc Biệt Ưu Đãi");
            assertThat(text).contains("Sessions Included").contains("5");
            assertThat(text).contains("Payment Confirmed By").contains("PAYOS (online gateway)");
        }
    }
}
