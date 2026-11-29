package kz.damumed.web;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import kz.damumed.*;
import kz.damumed.model.*;
import kz.damumed.service.*;

public final class WebServer implements AutoCloseable {
  private final Clinic clinic;
  private final HttpServer server;
  private final boolean demo;
  private final ExecutorService workers =
      new ThreadPoolExecutor(
          4,
          8,
          60,
          TimeUnit.SECONDS,
          new ArrayBlockingQueue<>(128),
          new ThreadPoolExecutor.CallerRunsPolicy());
  private final Gson json = new Gson();

  public WebServer(Clinic clinic, int port, boolean demo) throws IOException {
    this.clinic = clinic;
    this.demo = demo;
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 64);
    server.setExecutor(workers);
    server.createContext("/", this::handle);
  }

  public void start() {
    server.start();
  }

  public int port() {
    return server.getAddress().getPort();
  }

  public void close() {
    server.stop(1);
    workers.shutdown();
  }

  private void handle(HttpExchange x) throws IOException {
    try {
      var h = x.getResponseHeaders();
      h.set("X-Content-Type-Options", "nosniff");
      h.set("Referrer-Policy", "no-referrer");
      h.set("X-Frame-Options", "DENY");
      h.set(
          "Content-Security-Policy",
          "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:;"
              + " object-src 'none'; base-uri 'none'; frame-ancestors 'none'");
      String path = x.getRequestURI().getPath();
      if (path.startsWith("/api/")) {
        h.set("Cache-Control", "no-store");
        api(x, path);
      } else serveFile(x, path);
    } catch (AppException e) {
      sendJson(x, e.status, Map.of("error", e.getMessage()));
    } catch (IllegalArgumentException | JsonParseException e) {
      sendJson(x, 400, Map.of("error", "Сұраудағы деректерді тексеріңіз."));
    } catch (Exception e) {
      System.err.println("Request failed: " + e.getClass().getSimpleName() + " " + e.getMessage());
      sendJson(x, 500, Map.of("error", "Сервер қатесі. Әрекетті қайталаңыз."));
    } finally {
      x.close();
    }
  }

  private void api(HttpExchange x, String path) throws Exception {
    String method = x.getRequestMethod();
    Checks.require(method.equals("GET") || method.equals("POST"), 405, "Әдіс қолдау таппайды.");
    boolean post = method.equals("POST");
    if (!post && path.equals("/api/health")) {
      sendJson(
          x,
          200,
          Map.of("mode", "java", "demo", demo, "date", LocalDate.now(clinic.clock).toString()));
      return;
    }
    JsonObject body = new JsonObject();
    if (post) {
      Checks.require(
          "Damumed".equals(x.getRequestHeaders().getFirst("X-Requested-With")),
          403,
          "Сұрау расталмады.");
      String origin = x.getRequestHeaders().getFirst("Origin");
      Checks.require(
          origin == null
              || origin.equals("http://127.0.0.1:" + port())
              || origin.equals("http://localhost:" + port()),
          403,
          "Сұрау көзіне рұқсат жоқ.");
      Checks.require(
          Optional.ofNullable(x.getRequestHeaders().getFirst("Content-Type"))
              .orElse("")
              .startsWith("application/json"),
          415,
          "JSON деректерін жіберіңіз.");
      byte[] bytes = x.getRequestBody().readNBytes(65537);
      Checks.require(bytes.length <= 65536, 413, "Сұрау тым үлкен.");
      body = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }
    if (post && path.equals("/api/login")) {
      var s = clinic.auth.login(str(body, "login"), str(body, "password"));
      x.getResponseHeaders()
          .add(
              "Set-Cookie",
              "DAMUMED_SESSION="
                  + s.token()
                  + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=28800");
      sendJson(x, 200, Map.of("user", publicUser(clinic.auth.user(s)), "csrf", s.csrf()));
      return;
    }
    if (post && path.equals("/api/register")) {
      clinic.auth.register(
          null, str(body, "name"), str(body, "login"), str(body, "password"), Role.PATIENT, null);
      sendJson(x, 201, Map.of("ok", true));
      return;
    }
    String token = cookie(x);
    var session = clinic.auth.session(token);
    User user = clinic.auth.user(session);
    if (post)
      Checks.require(
          session.csrf().equals(x.getRequestHeaders().getFirst("X-CSRF-Token")),
          403,
          "Сессияны жаңартып, қайта көріңіз.");
    if (!post) {
      switch (path) {
        case "/api/state" -> sendJson(x, 200, state(user, session.csrf()));
        case "/api/record" ->
            sendJson(x, 200, clinic.records.read(user, Long.parseLong(query(x, "patientId"))));
        case "/api/report.csv" -> {
          String csv = clinic.reports.csv(user).get(30, TimeUnit.SECONDS);
          clinic.db.tx(
              c -> {
                clinic.audit.log(c, "REPORT_EXPORTED", user.id(), 0);
                return null;
              });
          x.getResponseHeaders()
              .set("Content-Disposition", "attachment; filename=damumed-report.csv");
          send(
              x, 200, "text/csv; charset=utf-8", ("\ufeff" + csv).getBytes(StandardCharsets.UTF_8));
        }
        default -> throw new AppException(404, "API табылмады.");
      }
      return;
    }
    switch (path) {
      case "/api/logout" -> {
        clinic.auth.logout(token);
        x.getResponseHeaders()
            .add("Set-Cookie", "DAMUMED_SESSION=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0");
      }
      case "/api/appointments" ->
          clinic.booking.book(
              user,
              user.role() == Role.PATIENT ? user.id() : num(body, "patientId"),
              num(body, "doctorId"),
              str(body, "slot"));
      case "/api/cancel" -> clinic.booking.cancel(user, num(body, "id"));
      case "/api/check-in" -> clinic.queue.enqueue(user, num(body, "id"));
      case "/api/triage" ->
          clinic.queue.triage(user, num(body, "id"), UrgencyLevel.valueOf(str(body, "urgency")));
      case "/api/next" -> clinic.queue.nextPatient(user);
      case "/api/visits" ->
          clinic.records.complete(
              user, num(body, "appointmentId"), str(body, "diagnosis"), str(body, "treatment"));
      case "/api/users" -> {
        Role role = Role.valueOf(str(body, "role"));
        clinic.auth.register(
            user,
            str(body, "name"),
            str(body, "login"),
            str(body, "password"),
            role,
            role == Role.DOCTOR ? Specialty.valueOf(str(body, "specialty")) : null);
      }
      case "/api/user-active" ->
          clinic.auth.setActive(user, num(body, "id"), body.get("active").getAsBoolean());
      case "/api/specialty" ->
          clinic.auth.setSpecialty(
              user, num(body, "id"), Specialty.valueOf(str(body, "specialty")));
      case "/api/schedules" ->
          clinic.booking.addSchedule(
              user,
              num(body, "doctorId"),
              str(body, "date"),
              str(body, "from"),
              str(body, "to"),
              (int) num(body, "step"));
      case "/api/remove-slot" ->
          clinic.booking.removeSlot(user, num(body, "doctorId"), str(body, "slot"));
      default -> throw new AppException(404, "API табылмады.");
    }
    sendJson(x, 200, Map.of("ok", true));
  }

  private Map<String, Object> state(User user, String csrf) {
    List<User> all = clinic.users.findAll();
    List<Appointment> appointments = clinic.booking.visible(user);
    Set<Long> visibleIds = new HashSet<>();
    visibleIds.add(user.id());
    appointments.forEach(
        a -> {
          visibleIds.add(a.patientId());
          visibleIds.add(a.doctorId());
        });
    all.stream().filter(u -> u.role() == Role.DOCTOR).forEach(u -> visibleIds.add(u.id()));
    List<Map<String, Object>> people =
        all.stream()
            .filter(u -> user.role() == Role.ADMIN || visibleIds.contains(u.id()))
            .map(this::publicUser)
            .toList();
    List<Map<String, Object>> queues = new ArrayList<>();
    for (User d : all.stream().filter(u -> u.role() == Role.DOCTOR).toList()) {
      if (user.role() == Role.DOCTOR && user.id() != d.id()) continue;
      List<QueueEntry> list = clinic.queue.list(d.id());
      int position = 0;
      for (QueueEntry e : list) {
        if (e.state() == QueueState.WAITING) position++;
        if (user.role() == Role.PATIENT && e.patientId() != user.id()) continue;
        queues.add(
            Map.of(
                "id",
                e.id(),
                "appointmentId",
                e.appointmentId(),
                "patientId",
                e.patientId(),
                "doctorId",
                e.doctorId(),
                "urgency",
                e.urgency().name(),
                "arrivedAt",
                e.arrivedAt(),
                "state",
                e.state().name(),
                "position",
                e.state() == QueueState.SERVING ? 0 : position,
                "total",
                list.size()));
      }
    }
    Map<String, Object> state = new HashMap<>();
    state.put("user", publicUser(user));
    state.put("csrf", csrf);
    state.put("users", people);
    state.put("appointments", appointments);
    state.put("queue", queues);
    state.put("date", LocalDate.now(clinic.clock).toString());
    state.put("demo", demo);
    state.put(
        "schedules",
        all.stream()
            .filter(u -> u.role() == Role.DOCTOR && u.active())
            .map(u -> clinic.booking.available(u.id()))
            .toList());
    if (user.role() == Role.ADMIN) {
      state.put("report", clinic.reports.summary(user));
      state.put("audit", clinic.audit.entries());
    }
    return state;
  }

  private Map<String, Object> publicUser(User user) {
    Map<String, Object> result = new HashMap<>();
    result.put("id", user.id());
    result.put("name", user.name());
    result.put("role", user.role().name());
    result.put("active", user.active());
    result.put("permissions", user.permissions());
    if (user instanceof Doctor d) result.put("specialty", d.specialty().name());
    return result;
  }

  private void serveFile(HttpExchange x, String path) throws IOException {
    Checks.require(
        x.getRequestMethod().equals("GET") || x.getRequestMethod().equals("HEAD"),
        405,
        "Әдіс қолдау таппайды.");
    if (path.equals("/")) path = "/index.html";
    Checks.require(
        !path.contains("..") && !path.contains("\\") && !path.contains("\0"), 400, "Жол қате.");
    try (var in = WebServer.class.getResourceAsStream("/public" + path)) {
      if (in == null) throw new AppException(404, "Бет табылмады.");
      String type =
          path.endsWith(".css")
              ? "text/css; charset=utf-8"
              : path.endsWith(".js")
                  ? "text/javascript; charset=utf-8"
                  : path.endsWith(".png")
                      ? "image/png"
                      : path.endsWith(".svg")
                          ? "image/svg+xml"
                          : path.endsWith(".zip") ? "application/zip" : "text/html; charset=utf-8";
      if (x.getRequestMethod().equals("HEAD")) {
        x.getResponseHeaders().set("Content-Type", type);
        x.sendResponseHeaders(200, -1);
      } else send(x, 200, type, in.readAllBytes());
    }
  }

  private String cookie(HttpExchange x) {
    String c = x.getRequestHeaders().getFirst("Cookie");
    if (c == null) return null;
    for (String v : c.split(";")) {
      String[] pair = v.strip().split("=", 2);
      if (pair.length == 2 && pair[0].equals("DAMUMED_SESSION")) return pair[1];
    }
    return null;
  }

  private String query(HttpExchange x, String key) {
    String raw = x.getRequestURI().getRawQuery();
    if (raw != null)
      for (String part : raw.split("&")) {
        String[] p = part.split("=", 2);
        if (p[0].equals(key) && p.length == 2)
          return URLDecoder.decode(p[1], StandardCharsets.UTF_8);
      }
    throw new AppException(400, "Параметр жоқ: " + key);
  }

  private static String str(JsonObject b, String key) {
    Checks.require(b.has(key) && !b.get(key).isJsonNull(), 400, "Өрісті толтырыңыз: " + key);
    return b.get(key).getAsString();
  }

  private static long num(JsonObject b, String key) {
    return Long.parseLong(str(b, key));
  }

  private void sendJson(HttpExchange x, int status, Object value) throws IOException {
    send(
        x,
        status,
        "application/json; charset=utf-8",
        json.toJson(value).getBytes(StandardCharsets.UTF_8));
  }

  private void send(HttpExchange x, int status, String type, byte[] bytes) throws IOException {
    x.getResponseHeaders().set("Content-Type", type);
    x.sendResponseHeaders(status, bytes.length);
    x.getResponseBody().write(bytes);
  }
}
