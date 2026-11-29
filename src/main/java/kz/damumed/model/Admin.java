package kz.damumed.model;

import java.util.Set;

public final class Admin extends User {
  public Admin(long id, String name, String login, String hash, boolean active) {
    super(id, name, login, hash, active);
  }

  public Role role() {
    return Role.ADMIN;
  }

  public Set<String> permissions() {
    return Set.of("BOOK_ANY", "MANAGE_USERS", "MANAGE_SCHEDULE", "REPORTS");
  }
}
