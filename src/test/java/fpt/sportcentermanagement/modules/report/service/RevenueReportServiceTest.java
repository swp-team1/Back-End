package fpt.sportcentermanagement.modules.report.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RevenueReportServiceTest {

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ClassBookingRepository bookingRepository = mock(ClassBookingRepository.class);
    private final RevenueReportService service = new RevenueReportService(
            paymentRepository,
            userRepository,
            bookingRepository,
            "Asia/Ho_Chi_Minh"
    );

    @Test
    void reportsPaidRevenueAndCountsForInclusiveLocalDateRange() {
        LocalDate date = LocalDate.of(2026, 12, 8);
        when(paymentRepository.sumAmountByStatusAndPaidAt(
                org.mockito.ArgumentMatchers.eq(PaymentStatus.PAID),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(new BigDecimal("240000.00"));
        when(paymentRepository.countByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan(
                org.mockito.ArgumentMatchers.eq(PaymentStatus.PAID),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(2L);
        when(userRepository.countByRoleAndAccountStatusAndDeletedAtIsNull(
                UserRole.MEMBER,
                AccountStatus.ACTIVE
        )).thenReturn(12L);
        when(bookingRepository.countByStatusAndBookedAtGreaterThanEqualAndBookedAtLessThanAndDeletedAtIsNull(
                org.mockito.ArgumentMatchers.eq(BookingStatus.CONFIRMED),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(7L);

        var result = service.getRevenue(date, date);

        assertThat(result.paidRevenue()).isEqualByComparingTo("240000.00");
        assertThat(result.paidTransactions()).isEqualTo(2);
        assertThat(result.activeMembers()).isEqualTo(12);
        assertThat(result.confirmedBookings()).isEqualTo(7);
        assertThat(result.currency()).isEqualTo("VND");
        verify(paymentRepository).sumAmountByStatusAndPaidAt(
                PaymentStatus.PAID,
                date.atStartOfDay(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toInstant(),
                date.plusDays(1).atStartOfDay(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()
        );
    }

    @Test
    void rejectsReportRangesLongerThan366Days() {
        assertThatThrownBy(() -> service.getRevenue(
                LocalDate.of(2025, 1, 1),
                LocalDate.of(2026, 1, 2)
        )).isInstanceOf(fpt.sportcentermanagement.common.exception.BusinessException.class)
                .hasMessageContaining("366 days");
    }
}
