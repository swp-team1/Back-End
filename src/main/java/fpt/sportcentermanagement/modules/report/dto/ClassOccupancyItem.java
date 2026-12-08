package fpt.sportcentermanagement.modules.report.dto;

public record ClassOccupancyItem(
        Long sportClassId,
        String sportClassName,
        long sessionCount,
        long totalCapacity,
        long totalBookings,
        double occupancyRatePercent
) {
}
