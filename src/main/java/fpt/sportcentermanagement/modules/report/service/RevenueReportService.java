package fpt.sportcentermanagement.modules.report.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.report.dto.RevenueReportResponse;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;

@Service
public class RevenueReportService {

    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final ClassBookingRepository bookingRepository;
    private final ZoneId centerZone;

    public RevenueReportService(
            PaymentRepository paymentRepository,
            UserRepository userRepository,
            ClassBookingRepository bookingRepository,
            @org.springframework.beans.factory.annotation.Value("${app.center.time-zone:Asia/Ho_Chi_Minh}")
            String centerTimeZone) {
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.bookingRepository = bookingRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional(readOnly = true)
    public RevenueReportResponse getRevenue(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "A valid startDate and endDate are required");
        }
        if (endDate.isAfter(startDate.plusDays(365))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Revenue report range cannot exceed 366 days");
        }
        var from = startDate.atStartOfDay(centerZone).toInstant();
        var through = endDate.plusDays(1).atStartOfDay(centerZone).toInstant();
        BigDecimal revenue = paymentRepository.sumAmountByStatusAndPaidAt(PaymentStatus.PAID, from, through);
        long paidTransactions = paymentRepository.countByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan(
                PaymentStatus.PAID,
                from,
                through
        );
        long activeMembers = userRepository.countByRoleAndAccountStatusAndDeletedAtIsNull(
                UserRole.MEMBER,
                AccountStatus.ACTIVE
        );
        long confirmedBookings = bookingRepository
                .countByStatusAndBookedAtGreaterThanEqualAndBookedAtLessThanAndDeletedAtIsNull(
                        BookingStatus.CONFIRMED,
                        from,
                        through
                );
        return new RevenueReportResponse(
                startDate,
                endDate,
                "VND",
                revenue,
                paidTransactions,
                activeMembers,
                confirmedBookings
        );
    }
}
