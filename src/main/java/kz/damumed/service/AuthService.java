package kz.damumed.service;

import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import kz.damumed.dao.*;
import kz.damumed.model.*;

public final class AuthService {
  public record Session(String token, String csrf, long userId, Instant expires) {}

  private final Database db;
  private final UserDao users;
  private final AuditLogger audit;
  private final PasswordHasher hasher = new PasswordHasher();
  private final Map<String, Session> sessions = new ConcurrentHashMap<>();
  private final Map<String, List<Instant>> attempts = new ConcurrentHashMap<>();
  private final String dummyHash = hasher.hash("DummyPasswordForTiming");

  public AuthService(Database db, UserDao users, AuditLogger audit) {
    this.db = db;
    this.users = users;
    this.audit = audit;
  }

  public User register(
      User actor, String name, String login, String password, Role role, Specialty specialty) {
    if (actor == null)
      Checks.require(role == Role.PATIENT, 403, "Өз бетіңізше тек пациент ретінде тіркеле аласыз.");
    else Checks.role(actor, Role.ADMIN);
    String cleanName = Checks.text(name, 2, 100),
        cleanLogin = Checks.text(login, 3, 40).toLowerCase(Locale.ROOT);
    Checks.require(
        cleanLogin.matches("[a-z0-9_.-]+"), 400, "Логин: латын әріптері, сандар, нүкте, сызықша.");
    Checks.require(role != Role.DOCTOR || specialty != null, 400, "Дәрігер мамандығын таңдаңыз.");
    String hash = hasher.hash(password);
    return db.tx(
        c -> {
          User u = users.create(c, cleanName, cleanLogin, hash, role, specialty);
          audit.log(c, "USER_CREATED", actor == null ? u.id() : actor.id(), u.id());
          return u;
        });
  }

  public synchronized Session login(String login, String password) {
    String key = login == null ? "" : login.strip().toLowerCase(Locale.ROOT);
    Checks.require(key.length() <= 40, 400, "Логин тым ұзын.");
    Instant now = Instant.now();
    attempts.values().forEach(v -> v.removeIf(t -> t.isBefore(now.minusSeconds(900))));
    attempts.entrySet().removeIf(e -> e.getValue().isEmpty());
    Checks.require(
        attempts.size() < 10000 || attempts.containsKey(key), 429, "Кейінірек қайталаңыз.");
    List<Instant> failed = attempts.computeIfAbsent(key, k -> new ArrayList<>());
    Checks.require(failed.size() < 10, 429, "Әрекет тым көп. 15 минуттан кейін қайталаңыз.");
    User user = users.byLogin(key).orElse(null);
    boolean valid = hasher.verify(password, user == null ? dummyHash : user.passwordHash());
    if (!valid || user == null || !user.active()) {
      failed.add(now);
      throw new AppException(401, "Логин немесе құпиясөз қате.");
    }
    attempts.remove(key);
    Session s = new Session(token(), token(), user.id(), now.plusSeconds(8 * 3600));
    sessions.put(s.token(), s);
    db.tx(
        c -> {
          audit.log(c, "LOGIN", user.id(), user.id());
          return null;
        });
    return s;
  }

  public Session session(String token) {
    Session s = token == null ? null : sessions.get(token);
    if (s != null
        && s.expires().isAfter(Instant.now())
        && users.findById(s.userId()).map(User::active).orElse(false)) return s;
    if (token != null) sessions.remove(token);
    throw new AppException(401, "Жүйеге кіріңіз.");
  }

  public User user(Session s) {
    return users.findById(s.userId()).orElseThrow(() -> new AppException(401, "Жүйеге кіріңіз."));
  }

  public void logout(String token) {
    Session s = sessions.remove(token);
    if (s != null)
      db.tx(
          c -> {
            audit.log(c, "LOGOUT", s.userId(), s.userId());
            return null;
          });
  }

  public void cleanup() {
    sessions.entrySet().removeIf(e -> e.getValue().expires().isBefore(Instant.now()));
  }

  public void setSpecialty(User actor, long id, Specialty specialty) {
    Checks.role(actor, Role.ADMIN);
    db.tx(
        c -> {
          Checks.require(
              Database.update(
                      c,
                      "UPDATE users SET specialty=? WHERE id=? AND role='DOCTOR'",
                      specialty.name(),
                      id)
                  == 1,
              404,
              "Дәрігер табылмады.");
          audit.log(c, "SPECIALTY_UPDATED", actor.id(), id);
          return null;
        });
  }

  public void setActive(User actor, long id, boolean active) {
    Checks.role(actor, Role.ADMIN);
    Checks.require(id != actor.id(), 400, "Өз есептік жазбаңызды бұғаттай алмайсыз.");
    db.tx(
        c -> {
          Checks.require(
              Database.update(c, "UPDATE users SET active=? WHERE id=?", active ? 1 : 0, id) == 1,
              404,
              "Пайдаланушы табылмады.");
          audit.log(c, "USER_ACTIVE_CHANGED", actor.id(), id);
          return null;
        });
    if (!active) sessions.entrySet().removeIf(e -> e.getValue().userId() == id);
  }

  private static String token() {
    byte[] b = new byte[32];
    new SecureRandom().nextBytes(b);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
  }
}
