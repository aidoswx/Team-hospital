package kz.damumed.model;

import java.util.Set;

public abstract class User implements Identifiable {
  private final long id;
  private final String name, login, passwordHash;
  private final boolean active;

  protected User(long id, String name, String login, String passwordHash, boolean active) {
    this.id = id;
    this.name = name;
    this.login = login;
    this.passwordHash = passwordHash;
    this.active = active;
  }

  public long id() {
    return id;
  }

  public String name() {
    return name;
  }

  public String login() {
    return login;
  }

  public String passwordHash() {
    return passwordHash;
  }

  public boolean active() {
    return active;
  }

  public abstract Role role();

  public abstract Set<String> permissions();
}
