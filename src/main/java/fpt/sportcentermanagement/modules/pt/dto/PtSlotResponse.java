package fpt.sportcentermanagement.modules.pt.dto;

import java.time.LocalTime;

public record PtSlotResponse(LocalTime startTime, LocalTime endTime) {
}
