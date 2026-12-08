package fpt.sportcentermanagement.modules.report.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.report.dto.ClassOccupancyItem;
import fpt.sportcentermanagement.modules.report.dto.PackageRevenueItem;
import fpt.sportcentermanagement.modules.report.dto.PaymentMethodRevenueItem;
import fpt.sportcentermanagement.modules.report.dto.RegistrationTimeSeriesPoint;
import fpt.sportcentermanagement.modules.report.dto.ReportGranularity;
import fpt.sportcentermanagement.modules.report.dto.RevenueReportResponse;
import fpt.sportcentermanagement.modules.report.dto.RevenueTimeSeriesPoint;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RevenueReportService {

    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final ClassBookingRepository bookingRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final ClassSessionRepository classSessionRepository;
    private final ZoneId centerZone;

    public RevenueReportService(
            PaymentRepository paymentRepository,
            UserRepository userRepository,
            ClassBookingRepository bookingRepository,
            String centerTimeZone) {
        this(paymentRepository, userRepository, bookingRepository, null, null, centerTimeZone);
    }

    @Autowired
    public RevenueReportService(
            PaymentRepository paymentRepository,
            UserRepository userRepository,
            ClassBookingRepository bookingRepository,
            MemberSubscriptionRepository subscriptionRepository,
            ClassSessionRepository classSessionRepository,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.bookingRepository = bookingRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.classSessionRepository = classSessionRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional(readOnly = true)
    public RevenueReportResponse getRevenue(LocalDate startDate, LocalDate endDate) {
        validateDateRange(startDate, endDate);
        Instant from = startDate.atStartOfDay(centerZone).toInstant();
        Instant through = endDate.plusDays(1).atStartOfDay(centerZone).toInstant();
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

    @Transactional(readOnly = true)
    public List<RevenueTimeSeriesPoint> getRevenueTimeSeries(
            LocalDate startDate,
            LocalDate endDate,
            ReportGranularity granularity) {
        validateDateRange(startDate, endDate);
        ReportGranularity effectiveGranularity = granularity != null ? granularity : ReportGranularity.DAY;
        Instant from = startDate.atStartOfDay(centerZone).toInstant();
        Instant through = endDate.plusDays(1).atStartOfDay(centerZone).toInstant();

        Map<String, BigDecimal> revenueByPeriod = new LinkedHashMap<>();
        Map<String, Long> countByPeriod = new LinkedHashMap<>();
        seedPeriods(startDate, endDate, effectiveGranularity, period -> {
            revenueByPeriod.put(period, BigDecimal.ZERO);
            countByPeriod.put(period, 0L);
        });

        List<Payment> payments = paymentRepository.findPaidInRange(PaymentStatus.PAID, from, through);
        for (Payment p : payments) {
            if (p.getPaidAt() == null) {
                continue;
            }
            LocalDate localDate = p.getPaidAt().atZone(centerZone).toLocalDate();
            String key = formatPeriod(localDate, effectiveGranularity);
            revenueByPeriod.computeIfPresent(key, (k, v) -> v.add(p.getAmount()));
            countByPeriod.computeIfPresent(key, (k, v) -> v + 1L);
        }

        List<RevenueTimeSeriesPoint> result = new ArrayList<>();
        for (String period : revenueByPeriod.keySet()) {
            result.add(new RevenueTimeSeriesPoint(
                    period,
                    revenueByPeriod.get(period),
                    countByPeriod.get(period)
            ));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<RegistrationTimeSeriesPoint> getRegistrationTimeSeries(
            LocalDate startDate,
            LocalDate endDate,
            ReportGranularity granularity) {
        validateDateRange(startDate, endDate);
        ReportGranularity effectiveGranularity = granularity != null ? granularity : ReportGranularity.DAY;
        Instant from = startDate.atStartOfDay(centerZone).toInstant();
        Instant through = endDate.plusDays(1).atStartOfDay(centerZone).toInstant();

        Map<String, Long> membersByPeriod = new LinkedHashMap<>();
        Map<String, Long> subsByPeriod = new LinkedHashMap<>();
        seedPeriods(startDate, endDate, effectiveGranularity, period -> {
            membersByPeriod.put(period, 0L);
            subsByPeriod.put(period, 0L);
        });

        for (Instant created : userRepository.findCreatedAtByRoleInRange(UserRole.MEMBER, from, through)) {
            String key = formatPeriod(created.atZone(centerZone).toLocalDate(), effectiveGranularity);
            membersByPeriod.computeIfPresent(key, (k, v) -> v + 1L);
        }
        if (subscriptionRepository != null) {
            for (Instant created : subscriptionRepository.findCreatedAtInRange(from, through)) {
                String key = formatPeriod(created.atZone(centerZone).toLocalDate(), effectiveGranularity);
                subsByPeriod.computeIfPresent(key, (k, v) -> v + 1L);
            }
        }

        List<RegistrationTimeSeriesPoint> result = new ArrayList<>();
        for (String period : membersByPeriod.keySet()) {
            result.add(new RegistrationTimeSeriesPoint(
                    period,
                    membersByPeriod.get(period),
                    subsByPeriod.get(period)
            ));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<PackageRevenueItem> getRevenueByPackage(LocalDate startDate, LocalDate endDate) {
        validateDateRange(startDate, endDate);
        Instant from = startDate.atStartOfDay(centerZone).toInstant();
        Instant through = endDate.plusDays(1).atStartOfDay(centerZone).toInstant();
        return paymentRepository.summarizePaidByPackage(PaymentStatus.PAID, from, through).stream()
                .map(row -> new PackageRevenueItem(
                        (Long) row[0],
                        (String) row[1],
                        ((Number) row[2]).longValue(),
                        (BigDecimal) row[3]
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentMethodRevenueItem> getRevenueByPaymentMethod(LocalDate startDate, LocalDate endDate) {
        validateDateRange(startDate, endDate);
        Instant from = startDate.atStartOfDay(centerZone).toInstant();
        Instant through = endDate.plusDays(1).atStartOfDay(centerZone).toInstant();
        return paymentRepository.summarizePaidByMethod(PaymentStatus.PAID, from, through).stream()
                .map(row -> new PaymentMethodRevenueItem(
                        (PaymentMethod) row[0],
                        ((Number) row[1]).longValue(),
                        (BigDecimal) row[2]
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClassOccupancyItem> getClassOccupancy(LocalDate startDate, LocalDate endDate) {
        validateDateRange(startDate, endDate);
        if (classSessionRepository == null) {
            return List.of();
        }
        List<ClassSession> sessions = classSessionRepository.findNonCancelledWithClassInDateRange(
                startDate, endDate, ClassSessionStatus.CANCELLED
        );

        Map<Long, OccupancyAccumulator> accumulators = new LinkedHashMap<>();
        for (ClassSession s : sessions) {
            long classId = s.getSportClass().getId();
            OccupancyAccumulator acc = accumulators.computeIfAbsent(
                    classId,
                    id -> new OccupancyAccumulator(id, s.getSportClass().getName())
            );
            acc.sessionCount++;
            acc.totalCapacity += s.getCapacity() != null ? s.getCapacity() : 0;
            acc.totalBookings += s.getCurrentBookings() != null ? s.getCurrentBookings() : 0;
        }

        return accumulators.values().stream()
                .map(acc -> {
                    double rate = acc.totalCapacity > 0
                            ? BigDecimal.valueOf(acc.totalBookings * 100.0 / acc.totalCapacity)
                                    .setScale(2, RoundingMode.HALF_UP)
                                    .doubleValue()
                            : 0.0;
                    return new ClassOccupancyItem(
                            acc.sportClassId,
                            acc.sportClassName,
                            acc.sessionCount,
                            acc.totalCapacity,
                            acc.totalBookings,
                            rate
                    );
                })
                .sorted(Comparator.comparingDouble(ClassOccupancyItem::occupancyRatePercent).reversed())
                .toList();
    }

    private void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "A valid startDate and endDate are required");
        }
        if (endDate.isAfter(startDate.plusDays(365))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Revenue report range cannot exceed 366 days");
        }
    }

    private void seedPeriods(
            LocalDate startDate,
            LocalDate endDate,
            ReportGranularity granularity,
            java.util.function.Consumer<String> registrar) {
        if (granularity == ReportGranularity.MONTH) {
            YearMonth current = YearMonth.from(startDate);
            YearMonth last = YearMonth.from(endDate);
            while (!current.isAfter(last)) {
                registrar.accept(current.toString());
                current = current.plusMonths(1);
            }
        } else {
            for (LocalDate d = startDate; !d.isAfter(endDate); d = d.plusDays(1)) {
                registrar.accept(d.toString());
            }
        }
    }

    private String formatPeriod(LocalDate date, ReportGranularity granularity) {
        return granularity == ReportGranularity.MONTH ? YearMonth.from(date).toString() : date.toString();
    }

    private static final class OccupancyAccumulator {
        final Long sportClassId;
        final String sportClassName;
        long sessionCount;
        long totalCapacity;
        long totalBookings;

        OccupancyAccumulator(Long sportClassId, String sportClassName) {
            this.sportClassId = sportClassId;
            this.sportClassName = sportClassName;
        }
    }
}
