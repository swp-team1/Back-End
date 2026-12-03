package fpt.sportcentermanagement.modules.report.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BadRequestException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    private static final ZoneId CENTER_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Instant NOW = Instant.parse("2026-12-02T08:00:00Z");

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ClassBookingRepository classBookingRepository;

    private ReportService reportService;

    @BeforeEach
    void setUp() {
        reportService = new ReportService(
                paymentRepository,
                userRepository,
                classBookingRepository,
                Clock.fixed(NOW, ZoneOffset.UTC),
                CENTER_ZONE.getId()
        );
    }

    @Test
    void reportUsesCenterTimezoneAndIncludesBothCalendarDates() {
        LocalDate startDate = LocalDate.of(2026, 12, 1);
        LocalDate endDate = LocalDate.of(2026, 12, 2);
        Instant startInclusive = Instant.parse("2026-11-30T17:00:00Z");
        Instant endExclusive = Instant.parse("2026-12-02T17:00:00Z");
        when(paymentRepository.sumAmountByStatusAndPaidAtRange(
                PaymentStatus.PAID,
                startInclusive,
                endExclusive
        )).thenReturn(new BigDecimal("250000"));
        when(paymentRepository.countByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan(
                PaymentStatus.PAID,
                startInclusive,
                endExclusive
        )).thenReturn(2L);
        when(userRepository.countByRoleAndAccountStatus(UserRole.MEMBER, AccountStatus.ACTIVE)).thenReturn(9L);
        when(classBookingRepository.countByStatusAndBookedAtGreaterThanEqualAndBookedAtLessThan(
                BookingStatus.CONFIRMED,
                startInclusive,
                endExclusive
        )).thenReturn(3L);

        var response = reportService.getRevenueReport(startDate, endDate);

        assertEquals(new BigDecimal("250000"), response.totalRevenue());
        assertEquals(2L, response.paidPaymentCount());
        assertEquals(9L, response.activeMemberCount());
        assertEquals(3L, response.confirmedBookingCount());
        verify(paymentRepository).sumAmountByStatusAndPaidAtRange(
                PaymentStatus.PAID,
                startInclusive,
                endExclusive
        );
    }

    @Test
    void rejectsDateRangeLongerThan366CalendarDays() {
        assertThrows(
                BadRequestException.class,
                () -> reportService.getRevenueReport(
                        LocalDate.of(2025, 12, 1),
                        LocalDate.of(2026, 12, 2)
                )
        );
    }
}
