package fpt.sportcentermanagement.modules.report.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.report.dto.ClassOccupancyItem;
import fpt.sportcentermanagement.modules.report.dto.PackageRevenueItem;
import fpt.sportcentermanagement.modules.report.dto.PaymentMethodRevenueItem;
import fpt.sportcentermanagement.modules.report.dto.RegistrationTimeSeriesPoint;
import fpt.sportcentermanagement.modules.report.dto.ReportGranularity;
import fpt.sportcentermanagement.modules.report.dto.RevenueReportResponse;
import fpt.sportcentermanagement.modules.report.dto.RevenueTimeSeriesPoint;
import fpt.sportcentermanagement.modules.report.service.RevenueReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports", description = "Center management revenue, registration, and class occupancy analytics")
@PreAuthorize("hasRole('MANAGER')")
public class RevenueReportController {

    private final RevenueReportService revenueReportService;

    public RevenueReportController(RevenueReportService revenueReportService) {
        this.revenueReportService = revenueReportService;
    }

    @GetMapping("/revenue")
    @Operation(summary = "Summary revenue and KPI counts for a date range")
    public ResponseEntity<ApiResponse<RevenueReportResponse>> getRevenue(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(ApiResponse.success(revenueReportService.getRevenue(startDate, endDate)));
    }

    @GetMapping("/revenue/series")
    @Operation(summary = "Revenue time series grouped by DAY or MONTH")
    public ResponseEntity<ApiResponse<List<RevenueTimeSeriesPoint>>> getRevenueSeries(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "DAY") ReportGranularity granularity) {
        return ResponseEntity.ok(ApiResponse.success(
                revenueReportService.getRevenueTimeSeries(startDate, endDate, granularity)
        ));
    }

    @GetMapping("/registrations/series")
    @Operation(summary = "Member and subscription registration time series grouped by DAY or MONTH")
    public ResponseEntity<ApiResponse<List<RegistrationTimeSeriesPoint>>> getRegistrationSeries(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "DAY") ReportGranularity granularity) {
        return ResponseEntity.ok(ApiResponse.success(
                revenueReportService.getRegistrationTimeSeries(startDate, endDate, granularity)
        ));
    }

    @GetMapping("/revenue/by-package")
    @Operation(summary = "Paid revenue breakdown by membership package")
    public ResponseEntity<ApiResponse<List<PackageRevenueItem>>> getRevenueByPackage(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(ApiResponse.success(revenueReportService.getRevenueByPackage(startDate, endDate)));
    }

    @GetMapping("/revenue/by-payment-method")
    @Operation(summary = "Paid revenue breakdown by payment method")
    public ResponseEntity<ApiResponse<List<PaymentMethodRevenueItem>>> getRevenueByPaymentMethod(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(ApiResponse.success(
                revenueReportService.getRevenueByPaymentMethod(startDate, endDate)
        ));
    }

    @GetMapping("/classes/occupancy")
    @Operation(summary = "Class occupancy rate aggregated across scheduled/completed sessions")
    public ResponseEntity<ApiResponse<List<ClassOccupancyItem>>> getClassOccupancy(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(ApiResponse.success(revenueReportService.getClassOccupancy(startDate, endDate)));
    }
}
