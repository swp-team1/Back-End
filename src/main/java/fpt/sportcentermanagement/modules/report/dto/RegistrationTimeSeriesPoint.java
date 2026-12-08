package fpt.sportcentermanagement.modules.report.dto;

public record RegistrationTimeSeriesPoint(
        String period,
        long newMembers,
        long newSubscriptions
) {
}
