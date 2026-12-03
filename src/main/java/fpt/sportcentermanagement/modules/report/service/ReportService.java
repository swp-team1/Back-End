package fpt.sportcentermanagement.modules.report.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BadRequestException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.report.dto.RevenueReportResponse;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

@Service
public class ReportService {

    private static final long MAX_REPORT_RANGE_DAYS = 366;

    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final ClassBookingRepository classBookingRepository;
    private final Clock clock;
    private final ZoneId centerZone;

    public ReportService(
            PaymentRepository paymentRepository,
            UserRepository userRepository,
            ClassBookingRepository classBookingRepository,
            Clock clock,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.classBookingRepository = classBookingRepository;
        this.clock = clock;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional(readOnly = true)
    public RevenueReportResponse getRevenueReport(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new BadRequestException("A valid startDate and endDate range is required");
        }
        if (ChronoUnit.DAYS.between(startDate, endDate) + 1 > MAX_REPORT_RANGE_DAYS) {
            throw new BadRequestException("Report date range cannot exceed 366 days");
        }

        LocalDate today = LocalDate.now(clock.withZone(centerZone));
        if (endDate.isAfter(today)) {
            throw new BadRequestException("Report endDate cannot be in the future");
        }
        var startInclusive = startDate.atStartOfDay(centerZone).toInstant();
        var endExclusive = endDate.plusDays(1).atStartOfDay(centerZone).toInstant();
        BigDecimal totalRevenue = paymentRepository.sumAmountByStatusAndPaidAtRange(
                PaymentStatus.PAID,
                startInclusive,
                endExclusive
        );
        long paidPaymentCount = paymentRepository.countByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan(
                PaymentStatus.PAID,
                startInclusive,
                endExclusive
        );
        long activeMemberCount = userRepository.countByRoleAndAccountStatus(
                UserRole.MEMBER,
                AccountStatus.ACTIVE
        );
        long confirmedBookingCount = classBookingRepository.countByStatusAndBookedAtGreaterThanEqualAndBookedAtLessThan(
                BookingStatus.CONFIRMED,
                startInclusive,
                endExclusive
        );
        return new RevenueReportResponse(
                startDate,
                endDate,
                totalRevenue == null ? BigDecimal.ZERO : totalRevenue,
                paidPaymentCount,
                activeMemberCount,
                confirmedBookingCount
        );
    }
}
