package kz.damumed.model;

public enum UrgencyLevel {
  SHUGYL(1),
  KARAPAYIM(2);
  private final int priority;

  UrgencyLevel(int priority) {
    this.priority = priority;
  }

  public int priority() {
    return priority;
  }
}
