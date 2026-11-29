package kz.damumed.model;

import java.util.Set;

public final class Doctor extends User {
  private final Specialty specialty;

  public Doctor(
      long id, String name, String login, String hash, boolean active, Specialty specialty) {
    super(id, name, login, hash, active);
    this.specialty = specialty;
  }

  public Specialty specialty() {
    return specialty;
  }

  public Role role() {
    return Role.DOCTOR;
  }

  public Set<String> permissions() {
    return Set.of("TRIAGE", "CALL_NEXT", "WRITE_VISIT", "READ_ASSIGNED_RECORD");
  }
}
