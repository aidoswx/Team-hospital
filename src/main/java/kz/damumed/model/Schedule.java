package kz.damumed.model;

import java.util.List;

public record Schedule(long doctorId, List<String> workSlots) {
  public Schedule {
    workSlots = List.copyOf(workSlots);
  }

  public boolean isAvailable(String slot) {
    return workSlots.contains(slot);
  }
}
