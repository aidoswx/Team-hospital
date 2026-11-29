package kz.damumed.model;

import java.util.Set;

public final class Patient extends User {
  public Patient(long id, String name, String login, String hash, boolean active) {
    super(id, name, login, hash, active);
  }

  public Role role() {
    return Role.PATIENT;
  }

  public Set<String> permissions() {
    return Set.of("BOOK_SELF", "READ_OWN_RECORD");
  }
}
