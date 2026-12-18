package fpt.sportcentermanagement.modules.invoice.service;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPCellEvent;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.user.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class InvoicePdfService {

    private static final float MM = 2.8346457f;
    private static final float PAGE_W = PageSize.A4.getWidth();
    private static final float PAGE_H = PageSize.A4.getHeight();
    private static final float PAD_X = 18f * MM;
    private static final float HEADER_H = 58f * MM;
    private static final float HEADER_ORANGE_BAR_H = 2f * MM;

    private static final Color C_BLACK = new Color(0x0B, 0x0E, 0x10);
    private static final Color C_MARK_SHADOW = new Color(0x1A, 0x20, 0x23);
    private static final Color C_INK = new Color(0x14, 0x18, 0x1A);
    private static final Color C_MUTED = new Color(0x5A, 0x64, 0x60);
    private static final Color C_LINE = new Color(0xD3, 0xD8, 0xD5);
    private static final Color C_LINE_SOFT = new Color(0xEE, 0xF0, 0xEE);
    private static final Color C_ORANGE = new Color(0xFF, 0x5A, 0x1F);
    private static final Color C_ON_ORANGE = new Color(0x1A, 0x08, 0x00);
    private static final Color C_ON_BLACK = new Color(0xF2, 0xF4, 0xF1);
    private static final Color C_ON_BLACK_MUTED = new Color(0xA7, 0xB0, 0xAC);

    private static final String FONT_SANS_REGULAR = "fonts/BeVietnamPro-Regular.ttf";
    private static final String FONT_SANS_MEDIUM = "fonts/BeVietnamPro-Medium.ttf";
    private static final String FONT_SANS_SEMIBOLD = "fonts/BeVietnamPro-SemiBold.ttf";
    private static final String FONT_SANS_BOLD = "fonts/BeVietnamPro-Bold.ttf";
    private static final String FONT_DISPLAY_EXTRABOLD = "fonts/BigShouldersDisplay-ExtraBold.ttf";
    private static final String FONT_DISPLAY_BLACK = "fonts/BigShouldersDisplay-Black.ttf";
    private static final String FONT_FALLBACK = "font-fallback/LiberationSans-Regular.ttf";

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(VN_ZONE);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final String companyName;
    private final String companyAddress;
    private final String companyHotline;
    private final String companyEmail;

    public InvoicePdfService() {
        this(
                "Trung tâm thể thao SportCore",
                "Lô E2a-7, Đường D1, Khu Công nghệ cao, P. Tăng Nhơn Phú, TP. Hồ Chí Minh",
                "1900 0000",
                "hotro@sportcore.vn"
        );
    }

    @Autowired
    public InvoicePdfService(
            @Value("${app.invoice.company.name:Trung tâm thể thao SportCore}") String companyName,
            @Value("${app.invoice.company.address:Lô E2a-7, Đường D1, Khu Công nghệ cao, P. Tăng Nhơn Phú, TP. Hồ Chí Minh}") String companyAddress,
            @Value("${app.invoice.company.hotline:1900 0000}") String companyHotline,
            @Value("${app.invoice.company.email:hotro@sportcore.vn}") String companyEmail) {
        this.companyName = blankToDefault(companyName, "Trung tâm thể thao SportCore");
        this.companyAddress = blankToDefault(companyAddress, "TP. Hồ Chí Minh");
        this.companyHotline = blankToDefault(companyHotline, "1900 0000");
        this.companyEmail = blankToDefault(companyEmail, "hotro@sportcore.vn");
    }

    public byte[] exportInvoicePdf(Invoice invoice) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // Margin top = HEADER_H để phần body bắt đầu ngay dưới dải đầu trang, footer vẽ sát đáy trang.
            Document document = new Document(PageSize.A4, PAD_X, PAD_X, HEADER_H, 28f * MM);
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.open();

            FontSet fonts = loadFontSet();
            Payment payment = invoice != null ? invoice.getPayment() : null;
            MemberSubscription subscription = payment != null ? payment.getSubscription() : null;
            User member = subscription != null ? subscription.getMember() : null;
            MembershipPackage pkg = subscription != null ? subscription.getMembershipPackage() : null;

            String invoiceNo = invoice != null && invoice.getInvoiceNumber() != null
                    ? invoice.getInvoiceNumber()
                    : "-";
            String issuedAtStr = invoice != null && invoice.getIssuedAt() != null
                    ? TS_FMT.format(invoice.getIssuedAt())
                    : "-";
            String paidAtStr = payment != null && payment.getPaidAt() != null
                    ? TS_FMT.format(payment.getPaidAt())
                    : "-";
            String subIdStr = subscription != null && subscription.getId() != null
                    ? "#" + subscription.getId()
                    : "-";

            // 1. Dải đầu trang (canvas tuyệt đối)
            drawHeaderBanner(writer, fonts, invoiceNo);

            // 2. Dải thông tin nhanh (4 cột)
            document.add(buildMetaStrip(fonts, invoiceNo, issuedAtStr, paidAtStr, subIdStr));

            // 3. Khách hàng & Giao dịch (2 cột)
            document.add(buildCustomerAndPaymentColumns(fonts, member, payment));

            // 4. Bảng gói tập
            document.add(buildSectionTitle("Gói tập", fonts, PAGE_W - 2f * PAD_X));
            document.add(buildPackageTable(fonts, invoice, subscription, pkg, payment));

            // 5. Dấu thanh toán + Tổng tiền + Bằng chữ
            BigDecimal rawTotal = invoice != null && invoice.getTotalAmount() != null
                    ? invoice.getTotalAmount()
                    : (payment != null ? payment.getAmount() : null);
            BigDecimal rawSubtotal = subscription != null && subscription.getPriceAtPurchase() != null
                    ? subscription.getPriceAtPurchase()
                    : rawTotal;
            document.add(buildTotalsSection(fonts, payment, rawSubtotal, rawTotal));
            document.add(buildAmountInWords(fonts, rawTotal));

            // 6. Chân trang cố định sát đáy A4
            drawFooter(writer, fonts);

            document.close();
            return out.toByteArray();
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("Failed to generate invoice PDF", ex);
        }
    }

    private void drawHeaderBanner(PdfWriter writer, FontSet fonts, String invoiceNumber) {
        PdfContentByte under = writer.getDirectContentUnder();
        PdfContentByte over = writer.getDirectContent();

        float headerBottom = PAGE_H - HEADER_H;

        // Nền đen + cắt phần logo chìm tràn ra ngoài dải đầu
        under.saveState();
        under.setColorFill(C_BLACK);
        under.rectangle(0f, headerBottom, PAGE_W, HEADER_H);
        under.fill();

        under.rectangle(0f, headerBottom, PAGE_W, HEADER_H);
        under.clip();
        under.newPath();

        // Logo chìm góc phải (rộng 100mm, lệch phải 30mm, lệch dưới 16mm)
        drawDumbbellMark(under, PAGE_W + 30f * MM - 100f * MM, headerBottom - 16f * MM, 100f * MM, 60f * MM, C_MARK_SHADOW);
        under.restoreState();

        // Vạch cam 2mm ở đáy dải đầu
        over.saveState();
        over.setColorFill(C_ORANGE);
        over.rectangle(0f, headerBottom, PAGE_W, HEADER_ORANGE_BAR_H);
        over.fill();

        float leftX = PAD_X;
        float topY = PAGE_H - 14f * MM;
        float logoW = 12.3f * MM;
        float logoH = 7.4f * MM;

        // Logo cam + chữ SportCore
        drawDumbbellMark(over, leftX, topY - logoH - 1.5f, logoW, logoH, C_ORANGE);
        ColumnText.showTextAligned(
                over,
                Element.ALIGN_LEFT,
                new Phrase("SportCore", fonts.display23OnBlack),
                leftX + logoW + 3.5f * MM,
                topY - logoH - 0.5f,
                0f
        );

        // Thông tin trung tâm bên trái
        float infoTop = topY - logoH - 6.5f * MM;
        ColumnText ctLeft = new ColumnText(over);
        ctLeft.setSimpleColumn(leftX, headerBottom + 4f * MM, PAGE_W * 0.62f, infoTop);
        Paragraph pComp = new Paragraph(companyName, fonts.companyName);
        pComp.setLeading(13f);
        pComp.setSpacingAfter(2f);
        ctLeft.addElement(pComp);

        Paragraph pAddr = new Paragraph(companyAddress, fonts.companyMuted);
        pAddr.setLeading(12.5f);
        pAddr.setSpacingAfter(2f);
        ctLeft.addElement(pAddr);

        Paragraph pContact = new Paragraph();
        pContact.setLeading(12.5f);
        pContact.add(new Chunk("Hotline " + companyHotline + "   ", fonts.companyMuted));
        pContact.add(new Chunk("•", new Font(fonts.sansRegularBase, 8.5f, Font.NORMAL, C_ORANGE)));
        pContact.add(new Chunk("   " + companyEmail, fonts.companyMuted));
        ctLeft.addElement(pContact);
        ctLeft.go();

        // Tiêu đề Hóa đơn bên phải
        float rightX = PAGE_W - PAD_X;
        ColumnText.showTextAligned(
                over,
                Element.ALIGN_RIGHT,
                new Phrase("Hóa đơn", fonts.display42Title),
                rightX,
                topY - 29f,
                0f
        );
        ColumnText.showTextAligned(
                over,
                Element.ALIGN_RIGHT,
                new Phrase("Phiếu thu thanh toán gói tập", fonts.companyMuted),
                rightX,
                topY - 45f,
                0f
        );

        Phrase noPhrase = new Phrase();
        noPhrase.add(new Chunk("Số ", new Font(fonts.sansRegularBase, 10f, Font.NORMAL, C_ON_BLACK_MUTED)));
        noPhrase.add(new Chunk(invoiceNumber, fonts.titleNoBold));
        ColumnText.showTextAligned(over, Element.ALIGN_RIGHT, noPhrase, rightX, topY - 60f, 0f);

        over.restoreState();
    }

    private void drawDumbbellMark(PdfContentByte cb, float x, float y, float w, float h, Color color) {
        cb.saveState();
        cb.setColorFill(color);
        float sx = w / 40f;
        float sy = h / 24f;
        // SVG coords use top-down Y; convert to PDF bottom-up Y: y + h - (svgY + svgH) * sy
        float[][] rects = {
                {2f, 8f, 4f, 8f},
                {8f, 3f, 6f, 18f},
                {26f, 3f, 6f, 18f},
                {34f, 8f, 4f, 8f},
                {14f, 10f, 12f, 4f}
        };
        for (float[] r : rects) {
            cb.rectangle(
                    x + r[0] * sx,
                    y + h - (r[1] + r[3]) * sy,
                    r[2] * sx,
                    r[3] * sy
            );
        }
        cb.fill();
        cb.restoreState();
    }

    private PdfPTable buildMetaStrip(FontSet fonts, String invoiceNo, String issuedAt, String paidAt, String subId) {
        PdfPTable meta = new PdfPTable(new float[]{1.3f, 1.0f, 1.0f, 0.8f});
        meta.setWidthPercentage(100);
        meta.setSpacingAfter(9f * MM);

        meta.addCell(metaCell("Số hóa đơn", invoiceNo, fonts, true));
        meta.addCell(metaCell("Ngày xuất", issuedAt, fonts, false));
        meta.addCell(metaCell("Thanh toán lúc", paidAt, fonts, false));
        meta.addCell(metaCell("Mã đăng ký gói", subId, fonts, false));
        return meta;
    }

    private PdfPCell metaCell(String label, String value, FontSet fonts, boolean first) {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.BOTTOM | (first ? 0 : Rectangle.LEFT));
        cell.setBorderColor(C_LINE);
        cell.setBorderWidth(0.75f);
        cell.setPaddingTop(5f * MM);
        cell.setPaddingBottom(5f * MM);
        cell.setPaddingLeft(first ? 0f : 5f * MM);
        cell.setPaddingRight(3f);

        Paragraph k = new Paragraph(label, fonts.metaLabel);
        k.setLeading(10f);
        k.setSpacingAfter(3f);
        cell.addElement(k);

        Paragraph v = new Paragraph(value, fonts.metaValue);
        v.setLeading(12f);
        cell.addElement(v);
        return cell;
    }

    private PdfPTable buildCustomerAndPaymentColumns(FontSet fonts, User member, Payment payment) {
        // 2 cột bằng nhau cách 14mm (~7.5% tổng rộng)
        PdfPTable wrapper = new PdfPTable(new float[]{1f, 0.082f, 1f});
        wrapper.setWidthPercentage(100);
        wrapper.setSpacingAfter(9f * MM);

        List<String[]> customerRows = new ArrayList<>();
        customerRows.add(new String[]{"Họ tên", member != null && member.getFullName() != null ? member.getFullName() : "-"});
        customerRows.add(new String[]{"Email", member != null && member.getEmail() != null ? member.getEmail() : "-"});
        if (member != null && member.getPhone() != null && !member.getPhone().isBlank()) {
            customerRows.add(new String[]{"Số điện thoại", member.getPhone().trim()});
        }
        customerRows.add(new String[]{"Mã hội viên", member != null && member.getId() != null ? "#" + member.getId() : "-"});

        List<String[]> txRows = new ArrayList<>();
        txRows.add(new String[]{"Phương thức", formatPaymentMethod(payment)});
        if (payment != null && payment.getTransactionReference() != null && !payment.getTransactionReference().isBlank()) {
            txRows.add(new String[]{"Mã giao dịch", payment.getTransactionReference().trim()});
        }
        txRows.add(new String[]{"Xác nhận bởi", formatConfirmedBy(payment)});
        txRows.add(new String[]{"Mã thanh toán", payment != null && payment.getId() != null ? "#" + payment.getId() : "-"});

        wrapper.addCell(wrapColumnBlock("Khách hàng", customerRows, fonts));

        PdfPCell gap = new PdfPCell(new Phrase(""));
        gap.setBorder(Rectangle.NO_BORDER);
        wrapper.addCell(gap);

        wrapper.addCell(wrapColumnBlock("Giao dịch", txRows, fonts));
        return wrapper;
    }

    private PdfPCell wrapColumnBlock(String title, List<String[]> rows, FontSet fonts) {
        PdfPCell outer = new PdfPCell();
        outer.setBorder(Rectangle.NO_BORDER);
        outer.setPadding(0f);

        PdfPTable heading = buildSectionTitle(title, fonts, 226f);
        heading.setSpacingAfter(2f);
        outer.addElement(heading);

        // Đường kẻ đậm 1.5pt dưới tiêu đề khối
        PdfPTable hr = new PdfPTable(1);
        hr.setWidthPercentage(100);
        hr.setSpacingAfter(2f);
        PdfPCell hrCell = new PdfPCell();
        hrCell.setFixedHeight(1.5f);
        hrCell.setBackgroundColor(C_INK);
        hrCell.setBorder(Rectangle.NO_BORDER);
        hr.addCell(hrCell);
        outer.addElement(hr);

        PdfPTable dl = new PdfPTable(new float[]{0.38f, 0.62f});
        dl.setWidthPercentage(100);
        for (int i = 0; i < rows.size(); i++) {
            String[] row = rows.get(i);
            boolean last = (i == rows.size() - 1);
            dl.addCell(kvCell(row[0], fonts.muted95, Element.ALIGN_LEFT, last));
            dl.addCell(kvCell(row[1], fonts.valueMedium, Element.ALIGN_RIGHT, last));
        }
        outer.addElement(dl);
        return outer;
    }

    private PdfPCell kvCell(String text, Font font, int align, boolean last) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setHorizontalAlignment(align);
        c.setPaddingTop(4f);
        c.setPaddingBottom(4.5f);
        c.setPaddingLeft(0f);
        c.setPaddingRight(0f);
        if (last) {
            c.setBorder(Rectangle.NO_BORDER);
        } else {
            c.setBorder(Rectangle.BOTTOM);
            c.setBorderColor(C_LINE_SOFT);
            c.setBorderWidth(0.5f);
        }
        return c;
    }

    private PdfPTable buildSectionTitle(String title, FontSet fonts, float totalWidthPt) {
        PdfPTable t = new PdfPTable(new float[]{11.5f, Math.max(40f, totalWidthPt - 11.5f)});
        t.setWidthPercentage(100);
        t.setSpacingAfter(3f);

        PdfPCell sq = new PdfPCell();
        sq.setBorder(Rectangle.NO_BORDER);
        sq.setPadding(0f);
        sq.setVerticalAlignment(Element.ALIGN_MIDDLE);
        sq.setCellEvent(new SquareBulletEvent(C_ORANGE, 2.4f * MM));
        t.addCell(sq);

        PdfPCell txt = new PdfPCell(new Phrase(title, fonts.sectionTitle));
        txt.setBorder(Rectangle.NO_BORDER);
        txt.setPadding(0f);
        txt.setPaddingBottom(2f);
        txt.setVerticalAlignment(Element.ALIGN_MIDDLE);
        t.addCell(txt);
        return t;
    }

    private PdfPTable buildPackageTable(
            FontSet fonts,
            Invoice invoice,
            MemberSubscription subscription,
            MembershipPackage pkg,
            Payment payment) {
        PdfPTable table = new PdfPTable(new float[]{0.46f, 0.16f, 0.16f, 0.22f});
        table.setWidthPercentage(100);

        table.addCell(thCell("Tên gói", Element.ALIGN_LEFT, fonts));
        table.addCell(thCell("Thời hạn", Element.ALIGN_LEFT, fonts));
        table.addCell(thCell("Số buổi", Element.ALIGN_LEFT, fonts));
        table.addCell(thCell("Thành tiền", Element.ALIGN_RIGHT, fonts));

        String packageName = invoice != null && invoice.getMembershipPackageName() != null
                ? invoice.getMembershipPackageName()
                : (pkg != null && pkg.getName() != null ? pkg.getName() : "-");

        PackageType pkgType = subscription != null && subscription.getPackageTypeAtPurchase() != null
                ? subscription.getPackageTypeAtPurchase()
                : (pkg != null ? pkg.getPackageType() : null);

        StringBuilder subLine1 = new StringBuilder();
        if (pkgType == PackageType.PERSONAL_TRAINING) {
            subLine1.append("PT 1-1");
            if (subscription != null && subscription.getSessionDurationMinutesAtPurchase() != null) {
                subLine1.append(", ").append(subscription.getSessionDurationMinutesAtPurchase()).append(" phút mỗi buổi");
            }
        } else if (pkgType == PackageType.GROUP_CLASS) {
            subLine1.append("Lớp nhóm");
        }

        String subLine2 = formatPeriodLine(
                subscription != null ? subscription.getStartDate() : null,
                subscription != null ? subscription.getEndDate() : null
        );

        PdfPCell cName = new PdfPCell();
        cName.setBorder(Rectangle.BOTTOM);
        cName.setBorderColor(C_INK);
        cName.setBorderWidth(1.5f);
        cName.setPaddingTop(4f * MM);
        cName.setPaddingBottom(4f * MM);
        cName.setPaddingLeft(0f);
        cName.setPaddingRight(3f * MM);

        Paragraph pName = new Paragraph(packageName, fonts.itemTitle);
        pName.setLeading(13.5f);
        pName.setSpacingAfter(2.5f);
        cName.addElement(pName);

        if (!subLine1.isEmpty()) {
            Paragraph p1 = new Paragraph(subLine1.toString(), fonts.itemSub);
            p1.setLeading(12f);
            cName.addElement(p1);
        }
        if (subLine2 != null) {
            Paragraph p2 = new Paragraph(subLine2, fonts.itemSub);
            p2.setLeading(12f);
            cName.addElement(p2);
        }
        table.addCell(cName);

        String durationText = subscription != null && subscription.getDurationDaysAtPurchase() != null
                ? subscription.getDurationDaysAtPurchase() + " ngày"
                : "-";
        table.addCell(tdCell(durationText, Element.ALIGN_LEFT, fonts.bodyMedium));

        String sessionsText = subscription != null && subscription.getSessionLimitAtPurchase() != null
                ? subscription.getSessionLimitAtPurchase() + " buổi"
                : "Không giới hạn";
        table.addCell(tdCell(sessionsText, Element.ALIGN_LEFT, fonts.bodyMedium));

        BigDecimal itemAmount = subscription != null && subscription.getPriceAtPurchase() != null
                ? subscription.getPriceAtPurchase()
                : (invoice != null && invoice.getTotalAmount() != null
                ? invoice.getTotalAmount()
                : (payment != null ? payment.getAmount() : null));
        table.addCell(tdCell(formatVnd(itemAmount), Element.ALIGN_RIGHT, fonts.valueSemiBold));

        return table;
    }

    private PdfPCell thCell(String text, int align, FontSet fonts) {
        PdfPCell cell = new PdfPCell(new Phrase(text, fonts.tableHeader));
        cell.setHorizontalAlignment(align);
        cell.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
        cell.setBorderColorTop(C_INK);
        cell.setBorderWidthTop(1.5f);
        cell.setBorderColorBottom(C_LINE);
        cell.setBorderWidthBottom(0.75f);
        cell.setPaddingTop(2.4f * MM);
        cell.setPaddingBottom(2.4f * MM);
        cell.setPaddingLeft(0f);
        cell.setPaddingRight(align == Element.ALIGN_RIGHT ? 0f : 3f * MM);
        return cell;
    }

    private PdfPCell tdCell(String text, int align, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_TOP);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(C_INK);
        cell.setBorderWidth(1.5f);
        cell.setPaddingTop(4f * MM);
        cell.setPaddingBottom(4f * MM);
        cell.setPaddingLeft(0f);
        cell.setPaddingRight(align == Element.ALIGN_RIGHT ? 0f : 3f * MM);
        return cell;
    }

    private PdfPTable buildTotalsSection(FontSet fonts, Payment payment, BigDecimal subtotal, BigDecimal total) {
        // Cột phải = 92mm (~260.8pt), phần còn lại là 204pt + gap ~28pt
        PdfPTable row = new PdfPTable(new float[]{204f, 28f, 261f});
        row.setWidthPercentage(100);
        row.setSpacingBefore(7f * MM);

        // Cột trái: Dấu Đã thanh toán (căn đáy)
        PdfPCell stampWrapper = new PdfPCell();
        stampWrapper.setBorder(Rectangle.NO_BORDER);
        stampWrapper.setVerticalAlignment(Element.ALIGN_BOTTOM);
        stampWrapper.setPadding(0f);
        stampWrapper.addElement(buildPaymentStamp(fonts, payment));
        row.addCell(stampWrapper);

        PdfPCell spacer = new PdfPCell(new Phrase(""));
        spacer.setBorder(Rectangle.NO_BORDER);
        row.addCell(spacer);

        // Cột phải: Tạm tính + Khối cam Tổng đã thanh toán
        PdfPCell sumWrapper = new PdfPCell();
        sumWrapper.setBorder(Rectangle.NO_BORDER);
        sumWrapper.setPadding(0f);

        PdfPTable subTbl = new PdfPTable(new float[]{0.45f, 0.55f});
        subTbl.setWidthPercentage(100);
        subTbl.setSpacingAfter(2.5f * MM);

        PdfPCell subLabel = new PdfPCell(new Phrase("Tạm tính", fonts.muted95));
        subLabel.setBorder(Rectangle.NO_BORDER);
        subLabel.setPadding(0f);
        subTbl.addCell(subLabel);

        PdfPCell subVal = new PdfPCell(new Phrase(formatVnd(subtotal), fonts.bodyMedium));
        subVal.setHorizontalAlignment(Element.ALIGN_RIGHT);
        subVal.setBorder(Rectangle.NO_BORDER);
        subVal.setPadding(0f);
        subTbl.addCell(subVal);
        sumWrapper.addElement(subTbl);

        String formattedTotal = formatVnd(total);
        boolean isRefunded = payment != null && payment.getStatus() == PaymentStatus.REFUNDED;
        Font amountFont = formattedTotal.length() > 11 ? fonts.display28Amount : fonts.display38Amount;

        PdfPTable totalBox = new PdfPTable(1);
        totalBox.setWidthPercentage(100);
        PdfPCell boxCell = new PdfPCell();
        boxCell.setPaddingTop(4f * MM);
        boxCell.setPaddingBottom(4.5f * MM);
        boxCell.setPaddingLeft(5f * MM);
        boxCell.setPaddingRight(5f * MM);
        if (isRefunded) {
            boxCell.setBorder(Rectangle.BOX);
            boxCell.setBorderColor(C_INK);
            boxCell.setBorderWidth(1.5f);
        } else {
            boxCell.setBackgroundColor(C_ORANGE);
            boxCell.setBorder(Rectangle.NO_BORDER);
        }

        Paragraph pTotalLabel = new Paragraph(isRefunded ? "Tổng đã hoàn tiền" : "Tổng đã thanh toán", fonts.totalLabel);
        pTotalLabel.setLeading(11f);
        pTotalLabel.setSpacingAfter(4f);
        boxCell.addElement(pTotalLabel);

        Paragraph pTotalAmount = new Paragraph(formattedTotal, amountFont);
        pTotalAmount.setAlignment(Element.ALIGN_RIGHT);
        pTotalAmount.setLeading(formattedTotal.length() > 11 ? 28f : 36f);
        boxCell.addElement(pTotalAmount);

        totalBox.addCell(boxCell);
        sumWrapper.addElement(totalBox);

        row.addCell(sumWrapper);
        return row;
    }

    private PdfPTable buildPaymentStamp(FontSet fonts, Payment payment) {
        boolean isRefunded = payment != null && payment.getStatus() == PaymentStatus.REFUNDED;
        String stampTitle = isRefunded ? "Đã hoàn tiền" : "Đã thanh toán";
        String stampSub = formatStampSubline(payment);

        PdfPTable stamp = new PdfPTable(new float[]{0.21f, 0.79f});
        stamp.setWidthPercentage(96f);
        stamp.setHorizontalAlignment(Element.ALIGN_LEFT);

        PdfPCell iconCell = new PdfPCell();
        iconCell.setFixedHeight(16f * MM);
        iconCell.setBorder(Rectangle.TOP | Rectangle.BOTTOM | Rectangle.LEFT);
        iconCell.setBorderColor(C_INK);
        iconCell.setBorderWidth(1.5f);
        iconCell.setPadding(0f);
        iconCell.setCellEvent(new StampCheckmarkEvent(!isRefunded));
        stamp.addCell(iconCell);

        PdfPCell textCell = new PdfPCell();
        textCell.setBorder(Rectangle.TOP | Rectangle.BOTTOM | Rectangle.RIGHT);
        textCell.setBorderColor(C_INK);
        textCell.setBorderWidth(1.5f);
        textCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        textCell.setPaddingTop(3f * MM);
        textCell.setPaddingBottom(3f * MM);
        textCell.setPaddingRight(4f * MM);
        textCell.setPaddingLeft(1f * MM);

        Paragraph pTitle = new Paragraph(stampTitle, fonts.display17Stamp);
        pTitle.setLeading(17f);
        pTitle.setSpacingAfter(2f);
        textCell.addElement(pTitle);

        Paragraph pSub = new Paragraph(stampSub, fonts.itemSub);
        pSub.setLeading(11f);
        textCell.addElement(pSub);

        stamp.addCell(textCell);
        return stamp;
    }

    private PdfPTable buildAmountInWords(FontSet fonts, BigDecimal total) {
        PdfPTable wordsTbl = new PdfPTable(1);
        wordsTbl.setWidthPercentage(100);
        wordsTbl.setSpacingBefore(5f * MM);

        Phrase p = new Phrase();
        p.add(new Chunk("Bằng chữ: ", fonts.wordsLabel));
        p.add(new Chunk(toVietnameseWords(total), fonts.wordsBold));

        PdfPCell cell = new PdfPCell(p);
        cell.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
        cell.setBorderColor(C_LINE);
        cell.setBorderWidth(0.75f);
        cell.setPaddingTop(3f * MM);
        cell.setPaddingBottom(3f * MM);
        cell.setPaddingLeft(0f);
        cell.setPaddingRight(0f);
        wordsTbl.addCell(cell);
        return wordsTbl;
    }

    private void drawFooter(PdfWriter writer, FontSet fonts) {
        PdfContentByte cb = writer.getDirectContent();

        // Vạch cam mép dưới 2mm
        cb.saveState();
        cb.setColorFill(C_ORANGE);
        cb.rectangle(0f, 0f, PAGE_W, 2f * MM);
        cb.fill();

        float leftX = PAD_X;
        float rightX = PAGE_W - PAD_X;
        float ruleY = 26f * MM;

        // Kẻ đậm 1.5pt phía trên chân trang
        cb.setColorFill(C_INK);
        cb.rectangle(leftX, ruleY, rightX - leftX, 1.5f);
        cb.fill();

        float contentTop = ruleY - 4f * MM;
        float bottomY = 6f * MM;

        // Cột trái: Lời cảm ơn & ghi chú pháp lý
        ColumnText ctLeft = new ColumnText(cb);
        ctLeft.setSimpleColumn(leftX, bottomY, leftX + 108f * MM, contentTop);
        Paragraph thanks = new Paragraph("Cảm ơn bạn đã tập luyện cùng SportCore.", fonts.display15Thanks);
        thanks.setLeading(16f);
        thanks.setSpacingAfter(3.5f);
        ctLeft.addElement(thanks);

        Paragraph note1 = new Paragraph("Phiếu thu nội bộ của trung tâm, không thay thế hóa đơn giá trị gia tăng.", fonts.footMuted);
        note1.setLeading(11.5f);
        ctLeft.addElement(note1);

        Paragraph note2 = new Paragraph("Cần hỗ trợ về hóa đơn, vui lòng liên hệ quầy lễ tân và cung cấp số hóa đơn.", fonts.footMuted);
        note2.setLeading(11.5f);
        ctLeft.addElement(note2);
        ctLeft.go();

        // Cột giữa phải: Hotline & email
        float contactRightX = rightX - 24f * MM;
        ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT, new Phrase("Hotline " + companyHotline, fonts.footMuted), contactRightX, bottomY + 12f, 0f);
        ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT, new Phrase(companyEmail, fonts.footMuted), contactRightX, bottomY + 1f, 0f);

        // Cột ngoài cùng bên phải: Trang 1/1
        ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT, new Phrase("Trang 1/1", fonts.footPage), rightX, bottomY + 1f, 0f);

        cb.restoreState();
    }

    private String formatPeriodLine(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            return null;
        }
        return "Dùng từ " + DATE_FMT.format(startDate) + " đến " + DATE_FMT.format(endDate);
    }

    private String formatPaymentMethod(Payment payment) {
        if (payment == null || payment.getMethod() == null) {
            return "-";
        }
        PaymentMethod method = payment.getMethod();
        PaymentProvider provider = payment.getProvider();
        return switch (method) {
            case CASH -> "Tiền mặt tại quầy";
            case BANK_TRANSFER -> "Chuyển khoản tại quầy";
            case ONLINE -> provider == PaymentProvider.SEPAY
                    ? "Chuyển khoản qua SePay"
                    : "Thanh toán trực tuyến";
        };
    }

    private String formatStampSubline(Payment payment) {
        if (payment == null || payment.getMethod() == null) {
            return "Đã ghi nhận giao dịch";
        }
        return switch (payment.getMethod()) {
            case CASH -> "Đã nhận tiền mặt tại quầy";
            case BANK_TRANSFER -> "Đã nhận chuyển khoản tại quầy";
            case ONLINE -> payment.getProvider() == PaymentProvider.SEPAY
                    ? "Đã nhận tiền qua SePay"
                    : "Đã xác nhận thanh toán trực tuyến";
        };
    }

    private String formatConfirmedBy(Payment payment) {
        if (payment == null) {
            return "Hệ thống";
        }
        if (payment.getReceivedBy() != null && payment.getReceivedBy().getFullName() != null) {
            return payment.getReceivedBy().getFullName();
        }
        if (payment.getMethod() == PaymentMethod.ONLINE) {
            return "Hệ thống, tự động";
        }
        return "Hệ thống";
    }

    static String formatVnd(BigDecimal amount) {
        if (amount == null) {
            return "-";
        }
        long rounded = amount.setScale(0, RoundingMode.HALF_UP).longValue();
        DecimalFormatSymbols symbols = new DecimalFormatSymbols();
        symbols.setGroupingSeparator('.');
        DecimalFormat df = new DecimalFormat("#,##0", symbols);
        df.setGroupingUsed(true);
        return df.format(rounded) + " ₫";
    }

    static String toVietnameseWords(BigDecimal amount) {
        if (amount == null) {
            return "-";
        }
        long value = amount.setScale(0, RoundingMode.HALF_UP).longValue();
        if (value == 0L) {
            return "Không đồng";
        }
        if (value < 0L) {
            return "Âm " + toVietnameseWords(BigDecimal.valueOf(-value)).toLowerCase();
        }

        final String[] units = {"", "nghìn", "triệu", "tỷ", "nghìn tỷ", "triệu tỷ"};
        List<Integer> groups = new ArrayList<>();
        long n = value;
        while (n > 0) {
            groups.add((int) (n % 1000L));
            n /= 1000L;
        }

        StringBuilder sb = new StringBuilder();
        for (int i = groups.size() - 1; i >= 0; i--) {
            int g = groups.get(i);
            if (g == 0) {
                continue;
            }
            boolean hasHigher = (i < groups.size() - 1);
            String groupWords = readThreeDigits(g, hasHigher);
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(groupWords);
            if (!units[i].isEmpty()) {
                sb.append(' ').append(units[i]);
            }
        }
        String result = sb.toString().trim() + " đồng";
        return Character.toUpperCase(result.charAt(0)) + result.substring(1);
    }

    private static String readThreeDigits(int number, boolean readZeroHundreds) {
        final String[] digits = {"không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"};
        int hundreds = number / 100;
        int tens = (number % 100) / 10;
        int ones = number % 10;

        StringBuilder sb = new StringBuilder();
        if (hundreds > 0 || readZeroHundreds) {
            sb.append(digits[hundreds]).append(" trăm");
        }
        if (tens > 1) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(digits[tens]).append(" mươi");
            if (ones == 1) {
                sb.append(" mốt");
            } else if (ones == 4) {
                sb.append(" tư");
            } else if (ones == 5) {
                sb.append(" lăm");
            } else if (ones > 0) {
                sb.append(' ').append(digits[ones]);
            }
        } else if (tens == 1) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append("mười");
            if (ones == 5) {
                sb.append(" lăm");
            } else if (ones > 0) {
                sb.append(' ').append(digits[ones]);
            }
        } else if (ones > 0) {
            if (!sb.isEmpty()) {
                sb.append(" linh ");
            }
            sb.append(digits[ones]);
        }
        return sb.toString();
    }

    private String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private FontSet loadFontSet() {
        BaseFont fallback = tryLoadBaseFont(FONT_FALLBACK);
        BaseFont sansReg = firstNonNull(tryLoadBaseFont(FONT_SANS_REGULAR), fallback);
        BaseFont sansMed = firstNonNull(tryLoadBaseFont(FONT_SANS_MEDIUM), sansReg);
        BaseFont sansSemi = firstNonNull(tryLoadBaseFont(FONT_SANS_SEMIBOLD), sansReg);
        BaseFont sansBold = firstNonNull(tryLoadBaseFont(FONT_SANS_BOLD), sansReg);
        BaseFont dispExtra = firstNonNull(tryLoadBaseFont(FONT_DISPLAY_EXTRABOLD), sansBold);
        BaseFont dispBlack = firstNonNull(tryLoadBaseFont(FONT_DISPLAY_BLACK), dispExtra);
        return new FontSet(sansReg, sansMed, sansSemi, sansBold, dispExtra, dispBlack);
    }

    private BaseFont tryLoadBaseFont(String resourcePath) {
        try {
            return BaseFont.createFont(resourcePath, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private BaseFont firstNonNull(BaseFont primary, BaseFont secondary) {
        return primary != null ? primary : secondary;
    }

    private static Font makeFont(BaseFont bf, float size, int fallbackStyle, Color color) {
        if (bf != null) {
            return new Font(bf, size, Font.NORMAL, color);
        }
        String family = fallbackStyle == Font.BOLD ? FontFactory.HELVETICA_BOLD : FontFactory.HELVETICA;
        return FontFactory.getFont(family, size, color);
    }

    private record SquareBulletEvent(Color color, float sizePt) implements PdfPCellEvent {
        @Override
        public void cellLayout(PdfPCell cell, Rectangle position, PdfContentByte[] canvases) {
            PdfContentByte cb = canvases[PdfPTable.TEXTCANVAS];
            cb.saveState();
            cb.setColorFill(color);
            float cx = position.getLeft();
            float cy = (position.getTop() + position.getBottom() - sizePt) / 2f;
            cb.rectangle(cx, cy, sizePt, sizePt);
            cb.fill();
            cb.restoreState();
        }
    }

    private record StampCheckmarkEvent(boolean orangeCheck) implements PdfPCellEvent {
        @Override
        public void cellLayout(PdfPCell cell, Rectangle position, PdfContentByte[] canvases) {
            PdfContentByte cb = canvases[PdfPTable.TEXTCANVAS];
            float boxSize = 9f * MM;
            float x = position.getLeft() + 3.5f * MM;
            float y = (position.getTop() + position.getBottom() - boxSize) / 2f;

            cb.saveState();
            cb.setColorFill(C_INK);
            cb.rectangle(x, y, boxSize, boxSize);
            cb.fill();

            // Dấu tích tương ứng SVG path "M6.5 12.5l3.5 3.5 7.5-8.5" trên viewBox 24x24
            float s = boxSize / 24f;
            cb.setColorStroke(orangeCheck ? C_ORANGE : Color.WHITE);
            cb.setLineWidth(2.4f);
            cb.setLineCap(PdfContentByte.LINE_CAP_PROJECTING_SQUARE);
            cb.moveTo(x + 6.5f * s, y + (24f - 12.5f) * s);
            cb.lineTo(x + 10.0f * s, y + (24f - 16.0f) * s);
            cb.lineTo(x + 17.5f * s, y + (24f - 7.5f) * s);
            cb.stroke();
            cb.restoreState();
        }
    }

    private static final class FontSet {
        final BaseFont sansRegularBase;
        final Font companyName;
        final Font companyMuted;
        final Font titleNoBold;
        final Font display23OnBlack;
        final Font display42Title;
        final Font display17Stamp;
        final Font display15Thanks;
        final Font display28Amount;
        final Font display38Amount;
        final Font metaLabel;
        final Font metaValue;
        final Font sectionTitle;
        final Font muted95;
        final Font valueMedium;
        final Font valueSemiBold;
        final Font bodyMedium;
        final Font tableHeader;
        final Font itemTitle;
        final Font itemSub;
        final Font totalLabel;
        final Font wordsLabel;
        final Font wordsBold;
        final Font footMuted;
        final Font footPage;

        FontSet(
                BaseFont sansReg,
                BaseFont sansMed,
                BaseFont sansSemi,
                BaseFont sansBold,
                BaseFont dispExtra,
                BaseFont dispBlack) {
            this.sansRegularBase = sansReg;
            this.companyName = makeFont(sansSemi, 9.5f, Font.BOLD, C_ON_BLACK);
            this.companyMuted = makeFont(sansReg, 8.5f, Font.NORMAL, C_ON_BLACK_MUTED);
            this.titleNoBold = makeFont(sansSemi, 10f, Font.BOLD, C_ON_BLACK);
            this.display23OnBlack = makeFont(dispExtra, 23f, Font.BOLD, C_ON_BLACK);
            this.display42Title = makeFont(dispBlack, 42f, Font.BOLD, C_ON_BLACK);
            this.display17Stamp = makeFont(dispExtra, 17f, Font.BOLD, C_INK);
            this.display15Thanks = makeFont(dispExtra, 15f, Font.BOLD, C_INK);
            this.display28Amount = makeFont(dispBlack, 28f, Font.BOLD, C_ON_ORANGE);
            this.display38Amount = makeFont(dispBlack, 38f, Font.BOLD, C_ON_ORANGE);
            this.metaLabel = makeFont(sansReg, 8f, Font.NORMAL, C_MUTED);
            this.metaValue = makeFont(sansSemi, 10f, Font.BOLD, C_INK);
            this.sectionTitle = makeFont(sansBold, 10.5f, Font.BOLD, C_INK);
            this.muted95 = makeFont(sansReg, 9.5f, Font.NORMAL, C_MUTED);
            this.valueMedium = makeFont(sansMed, 9.5f, Font.NORMAL, C_INK);
            this.valueSemiBold = makeFont(sansSemi, 9.5f, Font.BOLD, C_INK);
            this.bodyMedium = makeFont(sansMed, 9.5f, Font.NORMAL, C_INK);
            this.tableHeader = makeFont(sansSemi, 8f, Font.BOLD, C_MUTED);
            this.itemTitle = makeFont(sansBold, 11f, Font.BOLD, C_INK);
            this.itemSub = makeFont(sansReg, 8.5f, Font.NORMAL, C_MUTED);
            this.totalLabel = makeFont(sansSemi, 9f, Font.BOLD, C_ON_ORANGE);
            this.wordsLabel = makeFont(sansReg, 9f, Font.NORMAL, C_MUTED);
            this.wordsBold = makeFont(sansSemi, 9f, Font.BOLD, C_INK);
            this.footMuted = makeFont(sansReg, 8f, Font.NORMAL, C_MUTED);
            this.footPage = makeFont(sansSemi, 8f, Font.BOLD, C_INK);
        }
    }
}
