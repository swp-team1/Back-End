package fpt.sportcentermanagement.modules.invoice.service;

import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import fpt.sportcentermanagement.common.enums.PackageType;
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
    void bundledBrandFontsSupportAllVietnameseDiacriticsAndExportTemplatePdf() throws Exception {
        String vietnameseSample = "Nguyễn Văn Ánh - Gói Tập Thể Hình Đẳng Cấp Ưu Đãi Ố Ồ Ổ Ỗ Ộ Ớ Ờ Ở Ỡ Ợ Ứ Ừ Ử Ữ Ự Đ đ ₫";
        for (String fontPath : new String[]{
                "fonts/BeVietnamPro-Regular.ttf",
                "fonts/BeVietnamPro-Medium.ttf",
                "fonts/BeVietnamPro-SemiBold.ttf",
                "fonts/BeVietnamPro-Bold.ttf",
                "fonts/BigShouldersDisplay-ExtraBold.ttf",
                "fonts/BigShouldersDisplay-Black.ttf"
        }) {
            BaseFont font = BaseFont.createFont(fontPath, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            for (int i = 0; i < vietnameseSample.length(); i++) {
                char ch = vietnameseSample.charAt(i);
                assertThat(font.charExists(ch))
                        .as("Unicode character '%s' (U+%04X) should exist in %s", ch, (int) ch, fontPath)
                        .isTrue();
            }
        }

        User member = new User();
        member.setId(37L);
        member.setFullName("Nguyễn Thị Ánh Tuyết");
        member.setEmail("tuyet@example.com");
        member.setPhone("0900 000 000");

        MembershipPackage pkg = new MembershipPackage();
        pkg.setName("Gói Quý Pro");
        pkg.setPackageType(PackageType.GROUP_CLASS);

        MemberSubscription sub = new MemberSubscription();
        sub.setId(214L);
        sub.setMember(member);
        sub.setMembershipPackage(pkg);
        sub.setPackageTypeAtPurchase(PackageType.GROUP_CLASS);
        sub.setDurationDaysAtPurchase(90);
        sub.setPriceAtPurchase(new BigDecimal("1950000.00"));
        sub.setStartDate(LocalDate.of(2026, 12, 19));
        sub.setEndDate(LocalDate.of(2027, 3, 18));
        sub.setSessionLimitAtPurchase(null);

        Payment payment = new Payment();
        payment.setId(128L);
        payment.setSubscription(sub);
        payment.setMethod(PaymentMethod.ONLINE);
        payment.setProvider(PaymentProvider.SEPAY);
        payment.setStatus(PaymentStatus.PAID);
        payment.setTransactionReference("FT26352904817");
        payment.setPaidAt(Instant.parse("2026-12-18T08:41:00Z"));
        payment.setAmount(new BigDecimal("1950000.00"));

        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber("INV-000000000128");
        invoice.setMembershipPackageName(pkg.getName());
        invoice.setIssuedAt(Instant.parse("2026-12-18T08:42:00Z"));
        invoice.setTotalAmount(new BigDecimal("1950000.00"));
        invoice.setPayment(payment);

        byte[] pdfBytes = invoicePdfService.exportInvoicePdf(invoice);
        assertThat(new String(pdfBytes, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");

        try (PdfReader reader = new PdfReader(pdfBytes)) {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(text).contains("SportCore");
            assertThat(text).contains("Hóa đơn");
            assertThat(text).contains("INV-000000000128");
            assertThat(text).contains("Nguyễn Thị Ánh Tuyết");
            assertThat(text).contains("0900 000 000");
            assertThat(text).contains("Gói Quý Pro");
            assertThat(text).contains("Lớp nhóm");
            assertThat(text).contains("90 ngày");
            assertThat(text).contains("Không giới hạn");
            assertThat(text).contains("1.950.000 ₫");
            assertThat(text).contains("Chuyển khoản qua SePay");
            assertThat(text).contains("Hệ thống, tự động");
            assertThat(text).contains("Đã thanh toán");
            assertThat(text).contains("Một triệu chín trăm năm mươi nghìn đồng");
            assertThat(text).contains("Trang 1/1");
        }
    }

    @Test
    void ptPackageCashAndNullOptionalFieldsRenderSafely() throws Exception {
        User receptionist = new User();
        receptionist.setFullName("Lê Thu Hương");

        User member = new User();
        member.setId(44L);
        member.setFullName("Trần Minh Tuấn");
        member.setEmail("tuan@sportcore.vn");
        member.setPhone(null);

        MemberSubscription sub = new MemberSubscription();
        sub.setId(305L);
        sub.setMember(member);
        sub.setPackageTypeAtPurchase(PackageType.PERSONAL_TRAINING);
        sub.setSessionDurationMinutesAtPurchase(60);
        sub.setSessionLimitAtPurchase(10);
        sub.setDurationDaysAtPurchase(30);

        Payment payment = new Payment();
        payment.setId(309L);
        payment.setMethod(PaymentMethod.CASH);
        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setReceivedBy(receptionist);
        payment.setTransactionReference(null);
        payment.setSubscription(sub);

        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber("INV-000000000309");
        invoice.setMembershipPackageName("Gói PT 1-1 10 Buổi");
        invoice.setTotalAmount(new BigDecimal("3500000.00"));
        invoice.setPayment(payment);

        byte[] pdfBytes = invoicePdfService.exportInvoicePdf(invoice);
        try (PdfReader reader = new PdfReader(pdfBytes)) {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(text).contains("PT 1-1, 60 phút mỗi buổi");
            assertThat(text).contains("10 buổi");
            assertThat(text).contains("Tiền mặt tại quầy");
            assertThat(text).contains("Lê Thu Hương");
            assertThat(text).contains("Đã hoàn tiền");
            assertThat(text).contains("Ba triệu năm trăm nghìn đồng");
            // Hidden when null per FIELD_MAPPING.md
            assertThat(text).doesNotContain("Số điện thoại");
            assertThat(text).doesNotContain("Mã giao dịch");
        }
    }

    @Test
    void formatsVndAndVietnameseWordsCorrectly() {
        assertThat(InvoicePdfService.formatVnd(new BigDecimal("1950000.00"))).isEqualTo("1.950.000 ₫");
        assertThat(InvoicePdfService.toVietnameseWords(BigDecimal.ZERO)).isEqualTo("Không đồng");
        assertThat(InvoicePdfService.toVietnameseWords(new BigDecimal("2000"))).isEqualTo("Hai nghìn đồng");
        assertThat(InvoicePdfService.toVietnameseWords(new BigDecimal("105000"))).isEqualTo("Một trăm linh năm nghìn đồng");
        assertThat(InvoicePdfService.toVietnameseWords(new BigDecimal("1950000"))).isEqualTo("Một triệu chín trăm năm mươi nghìn đồng");
        assertThat(InvoicePdfService.toVietnameseWords(new BigDecimal("1250000000"))).isEqualTo("Một tỷ hai trăm năm mươi triệu đồng");
    }
}
