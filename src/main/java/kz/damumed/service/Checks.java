package kz.damumed.service;

import kz.damumed.model.*;

public final class Checks {
  private Checks() {}

  public static void require(boolean condition, int status, String message) {
    if (!condition) throw new AppException(status, message);
  }

  public static void role(User user, Role role) {
    require(user != null && user.active() && user.role() == role, 403, "Бұл әрекетке рұқсат жоқ.");
  }

  public static String text(String s, int min, int max) {
    require(
        s != null && s.strip().length() >= min && s.strip().length() <= max,
        400,
        "Өріс ұзындығы: " + min + "–" + max + " таңба.");
    return s.strip();
  }
}
