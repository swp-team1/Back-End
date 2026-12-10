package fpt.sportcentermanagement.modules.invoice.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class InvoicePdfService {

    private static final String UNICODE_FONT_RESOURCE = "font-fallback/LiberationSans-Regular.ttf";
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    public byte[] exportInvoicePdf(Invoice invoice) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 48, 48, 48, 48);
            PdfWriter.getInstance(document, out);
            document.open();

            BaseFont unicodeBaseFont = loadUnicodeBaseFont();
            Font titleFont = createFont(unicodeBaseFont, 18, Font.BOLD, new Color(15, 23, 42));
            Font subtitleFont = createFont(unicodeBaseFont, 10, Font.NORMAL, new Color(100, 116, 139));
            Font labelFont = createFont(unicodeBaseFont, 11, Font.BOLD, new Color(30, 41, 59));
            Font valueFont = createFont(unicodeBaseFont, 11, Font.NORMAL, new Color(51, 65, 85));

            Paragraph header = new Paragraph("SPORTS CENTER MANAGEMENT - INVOICE", titleFont);
            header.setAlignment(Element.ALIGN_CENTER);
            document.add(header);

            Paragraph subHeader = new Paragraph("Official Membership Payment Receipt", subtitleFont);
            subHeader.setAlignment(Element.ALIGN_CENTER);
            subHeader.setSpacingAfter(20f);
            document.add(subHeader);

            var payment = invoice.getPayment();
            var subscription = payment.getSubscription();
            var member = subscription.getMember();
            var pkg = subscription.getMembershipPackage();

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1.4f, 2.2f});

            addRow(table, "Invoice Number", invoice.getInvoiceNumber(), labelFont, valueFont);
            addRow(table, "Issued At", TS_FMT.format(invoice.getIssuedAt()), labelFont, valueFont);
            addRow(table, "Member Name", member != null ? member.getFullName() : "-", labelFont, valueFont);
            addRow(table, "Member Email", member != null ? member.getEmail() : "-", labelFont, valueFont);
            addRow(table, "Package", pkg != null ? pkg.getName() : "Membership #" + subscription.getId(), labelFont, valueFont);
            addRow(table, "Subscription Period",
                    subscription.getStartDate() + " to " + subscription.getEndDate(), labelFont, valueFont);
            addRow(table, "Payment Method", payment.getMethod().name(), labelFont, valueFont);
            if (payment.getProvider() != null) {
                addRow(table, "Payment Provider", payment.getProvider().name(), labelFont, valueFont);
            }
            Integer includedSessions = subscription.getSessionLimitAtPurchase();
            addRow(
                    table,
                    "Sessions Included",
                    includedSessions != null ? includedSessions.toString() : "Unlimited",
                    labelFont,
                    valueFont
            );
            String confirmedBy = payment.getReceivedBy() != null
                    ? payment.getReceivedBy().getFullName()
                    : payment.getProvider() != null ? payment.getProvider().name() + " (online gateway)" : "Payment system";
            addRow(table, "Payment Confirmed By", confirmedBy, labelFont, valueFont);
            addRow(table, "Transaction Ref",
                    payment.getTransactionReference() != null ? payment.getTransactionReference() : "-", labelFont, valueFont);
            addRow(table, "Paid At",
                    payment.getPaidAt() != null ? TS_FMT.format(payment.getPaidAt()) : "-", labelFont, valueFont);

            String formattedAmount = NumberFormat.getNumberInstance(Locale.US).format(invoice.getTotalAmount()) + " VND";
            addRow(table, "Total Amount", formattedAmount, labelFont, labelFont);

            document.add(table);

            Paragraph footer = new Paragraph(
                    "Thank you for training with Sports Center Management.",
                    subtitleFont
            );
            footer.setSpacingBefore(24f);
            footer.setAlignment(Element.ALIGN_CENTER);
            document.add(footer);

            document.close();
            return out.toByteArray();
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("Failed to generate invoice PDF", ex);
        }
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
        c1.setPadding(8f);
        c1.setBackgroundColor(new Color(248, 250, 252));
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(value != null ? value : "-", valueFont));
        c2.setPadding(8f);
        table.addCell(c2);
    }
}
