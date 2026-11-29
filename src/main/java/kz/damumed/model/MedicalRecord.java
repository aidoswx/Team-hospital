package kz.damumed.model;

import java.util.List;

public record MedicalRecord(long patientId, List<MedicalVisit> visits) {
  public MedicalRecord {
    visits = List.copyOf(visits);
  }
}
