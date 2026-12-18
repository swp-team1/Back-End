package fpt.sportcentermanagement.modules.invoice.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class InvoicePdfService {

    private static final String UNICODE_FONT_RESOURCE = "font-fallback/LiberationSans-Regular.ttf";
    private static final String BRAND_LOGO_RESOURCE = "static/sportcore-logo.png";
    private static final Color BRAND_ORANGE = new Color(0xFF, 0x5A, 0x1F);
    private static final Color BORDER_MUTED = new Color(203, 213, 225);
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    public byte[] exportInvoicePdf(Invoice invoice) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 48, 48, 42, 42);
            PdfWriter.getInstance(document, out);
            document.open();

            BaseFont unicodeBaseFont = loadUnicodeBaseFont();
            Font brandFont = createFont(unicodeBaseFont, 20, Font.BOLD, new Color(15, 23, 42));
            Font subtitleFont = createFont(unicodeBaseFont, 10, Font.NORMAL, new Color(100, 116, 139));
            Font labelFont = createFont(unicodeBaseFont, 10.5f, Font.BOLD, new Color(30, 41, 59));
            Font valueFont = createFont(unicodeBaseFont, 10.5f, Font.NORMAL, new Color(51, 65, 85));

            addBrandHeader(document, brandFont, subtitleFont);

            var payment = invoice != null ? invoice.getPayment() : null;
            var subscription = payment != null ? payment.getSubscription() : null;
            var member = subscription != null ? subscription.getMember() : null;
            var pkg = subscription != null ? subscription.getMembershipPackage() : null;

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1.4f, 2.2f});

            addRow(table, "Invoice Number",
                    invoice != null && invoice.getInvoiceNumber() != null ? invoice.getInvoiceNumber() : "-",
                    labelFont, valueFont);
            addRow(table, "Issued At",
                    invoice != null && invoice.getIssuedAt() != null ? TS_FMT.format(invoice.getIssuedAt()) : "-",
                    labelFont, valueFont);
            addRow(table, "Member Name",
                    member != null && member.getFullName() != null ? member.getFullName() : "-",
                    labelFont, valueFont);
            addRow(table, "Member Email",
                    member != null && member.getEmail() != null ? member.getEmail() : "-",
                    labelFont, valueFont);

            String packageName = invoice != null && invoice.getMembershipPackageName() != null
                    ? invoice.getMembershipPackageName()
                    : (pkg != null && pkg.getName() != null ? pkg.getName() : "-");
            addRow(table, "Package", packageName, labelFont, valueFont);

            PackageType packageType = subscription != null && subscription.getPackageTypeAtPurchase() != null
                    ? subscription.getPackageTypeAtPurchase()
                    : (pkg != null ? pkg.getPackageType() : null);
            if (packageType != null) {
                addRow(table, "Package Type", formatPackageType(packageType), labelFont, valueFont);
            }

            if (subscription != null && subscription.getSessionDurationMinutesAtPurchase() != null) {
                addRow(table, "Session Duration",
                        subscription.getSessionDurationMinutesAtPurchase() + " minutes/session",
                        labelFont, valueFont);
            }

            String period = subscription != null && subscription.getStartDate() != null && subscription.getEndDate() != null
                    ? subscription.getStartDate() + " to " + subscription.getEndDate()
                    : "-";
            addRow(table, "Subscription Period", period, labelFont, valueFont);

            Integer includedSessions = subscription != null ? subscription.getSessionLimitAtPurchase() : null;
            addRow(
                    table,
                    "Sessions Included",
                    includedSessions != null ? includedSessions.toString() : "Unlimited",
                    labelFont,
                    valueFont
            );

            if (payment != null && payment.getStatus() != null) {
                addRow(table, "Payment Status", payment.getStatus().name(), labelFont, valueFont);
            }

            addRow(table, "Payment Method",
                    payment != null && payment.getMethod() != null ? formatPaymentMethod(payment.getMethod()) : "-",
                    labelFont, valueFont);
            if (payment != null && payment.getProvider() != null) {
                addRow(table, "Payment Provider", payment.getProvider().name(), labelFont, valueFont);
            }

            String confirmedBy = payment == null
                    ? "Payment system"
                    : payment.getReceivedBy() != null
                    ? payment.getReceivedBy().getFullName()
                    : payment.getProvider() != null ? payment.getProvider().name() + " (online gateway)" : "Payment system";
            addRow(table, "Payment Confirmed By", confirmedBy, labelFont, valueFont);
            addRow(table, "Transaction Ref",
                    payment != null && payment.getTransactionReference() != null ? payment.getTransactionReference() : "-",
                    labelFont, valueFont);
            addRow(table, "Paid At",
                    payment != null && payment.getPaidAt() != null ? TS_FMT.format(payment.getPaidAt()) : "-",
                    labelFont, valueFont);

            String formattedAmount = invoice != null && invoice.getTotalAmount() != null
                    ? NumberFormat.getNumberInstance(Locale.US).format(invoice.getTotalAmount()) + " VND"
                    : "-";
            addRow(table, "Total Amount", formattedAmount, labelFont, labelFont);

            document.add(table);

            Paragraph footer = new Paragraph(
                    "Thank you for training with SportCore - Sports Center Management.",
                    subtitleFont
            );
            footer.setSpacingBefore(22f);
            footer.setAlignment(Element.ALIGN_CENTER);
            document.add(footer);

            document.close();
            return out.toByteArray();
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("Failed to generate invoice PDF", ex);
        }
    }

    private void addBrandHeader(Document document, Font brandFont, Font subtitleFont) {
        Image logo = loadBrandLogo();
        PdfPTable headerTable = new PdfPTable(logo != null ? new float[]{0.14f, 0.86f} : new float[]{1f});
        headerTable.setWidthPercentage(100);

        if (logo != null) {
            logo.scaleAbsolute(40f, 40f);
            PdfPCell logoCell = new PdfPCell(logo, false);
            logoCell.setBorder(Rectangle.NO_BORDER);
            logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            logoCell.setPadding(0f);
            logoCell.setPaddingBottom(10f);
            headerTable.addCell(logoCell);
        }

        PdfPCell titleCell = new PdfPCell();
        titleCell.setBorder(Rectangle.NO_BORDER);
        titleCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        titleCell.setPadding(0f);
        titleCell.setPaddingBottom(10f);

        Paragraph brandTitle = new Paragraph("SportCore", brandFont);
        brandTitle.setLeading(22f);
        titleCell.addElement(brandTitle);

        Paragraph subHeader = new Paragraph("Sports Center Management - Official Membership Payment Receipt", subtitleFont);
        subHeader.setLeading(14f);
        titleCell.addElement(subHeader);
        headerTable.addCell(titleCell);
        document.add(headerTable);

        PdfPTable accentLine = new PdfPTable(1);
        accentLine.setWidthPercentage(100);
        accentLine.setSpacingAfter(16f);
        PdfPCell lineCell = new PdfPCell();
        lineCell.setFixedHeight(2f);
        lineCell.setBackgroundColor(BRAND_ORANGE);
        lineCell.setBorder(Rectangle.NO_BORDER);
        accentLine.addCell(lineCell);
        document.add(accentLine);
    }

    private Image loadBrandLogo() {
        ClassPathResource resource = new ClassPathResource(BRAND_LOGO_RESOURCE);
        if (!resource.exists()) {
            return null;
        }
        try (InputStream in = resource.getInputStream()) {
            return Image.getInstance(in.readAllBytes());
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private String formatPackageType(PackageType packageType) {
        return switch (packageType) {
            case GROUP_CLASS -> "Group Class";
            case PERSONAL_TRAINING -> "Personal Training (PT 1-1)";
        };
    }

    private String formatPaymentMethod(PaymentMethod method) {
        return switch (method) {
            case CASH -> "Cash (At Counter)";
            case BANK_TRANSFER -> "Bank Transfer (At Counter)";
            case ONLINE -> "Online Payment";
        };
    }

    private BaseFont loadUnicodeBaseFont() {
        try {
            return BaseFont.createFont(UNICODE_FONT_RESOURCE, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private Font createFont(BaseFont unicodeBaseFont, float size, int style, Color color) {
        if (unicodeBaseFont != null) {
            return new Font(unicodeBaseFont, size, style, color);
        }
        String family = style == Font.BOLD ? FontFactory.HELVETICA_BOLD : FontFactory.HELVETICA;
        return FontFactory.getFont(family, size, color);
    }

    private void addRow(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, labelFont));
        c1.setPadding(7.5f);
        c1.setBorderColor(BORDER_MUTED);
        c1.setBackgroundColor(new Color(248, 250, 252));
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(value != null ? value : "-", valueFont));
        c2.setPadding(7.5f);
        c2.setBorderColor(BORDER_MUTED);
        table.addCell(c2);
    }
}
