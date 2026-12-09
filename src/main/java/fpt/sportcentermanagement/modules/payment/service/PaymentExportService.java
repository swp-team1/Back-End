package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class PaymentExportService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    public byte[] exportPaymentsExcel(List<PaymentResponse> payments) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Payments");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setBorderBottom(BorderStyle.THIN);

            String[] headers = {
                    "Payment ID", "Subscription ID", "Member ID", "Member Name",
                    "Amount (VND)", "Method", "Provider", "Status", "Transaction Ref",
                    "Paid At", "Created At", "Expires At", "Cancelled At", "Failure Reason"
            };
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (PaymentResponse p : payments) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(p.id() != null ? p.id() : 0);
                row.createCell(1).setCellValue(p.subscriptionId() != null ? p.subscriptionId() : 0);
                row.createCell(2).setCellValue(p.memberId() != null ? p.memberId() : 0);
                row.createCell(3).setCellValue(p.memberName() != null ? p.memberName() : "");
                row.createCell(4).setCellValue(p.amount() != null ? p.amount().doubleValue() : 0.0);
                row.createCell(5).setCellValue(p.paymentMethod() != null ? p.paymentMethod().name() : "");
                row.createCell(6).setCellValue(p.provider() != null ? p.provider().name() : "");
                row.createCell(7).setCellValue(p.status() != null ? p.status().name() : "");
                row.createCell(8).setCellValue(p.transactionReference() != null ? p.transactionReference() : "");
                row.createCell(9).setCellValue(p.paidAt() != null ? TS_FMT.format(p.paidAt()) : "");
                row.createCell(10).setCellValue(p.createdAt() != null ? TS_FMT.format(p.createdAt()) : "");
                row.createCell(11).setCellValue(p.expiresAt() != null ? TS_FMT.format(p.expiresAt()) : "");
                row.createCell(12).setCellValue(p.cancelledAt() != null ? TS_FMT.format(p.cancelledAt()) : "");
                row.createCell(13).setCellValue(p.failureReason() != null ? p.failureReason() : "");
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to export payments Excel file", ex);
        }
    }
}
