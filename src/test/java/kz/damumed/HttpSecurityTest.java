package kz.damumed;

import static org.junit.jupiter.api.Assertions.*;

import java.net.*;
import java.net.http.*;
import kz.damumed.web.WebServer;
import org.junit.jupiter.api.*;

class HttpSecurityTest extends Fixture {
  WebServer server;
  String base;
  HttpClient client = HttpClient.newHttpClient();

  @BeforeEach
  void start() throws Exception {
    server = new WebServer(clinic, 0, true);
    server.start();
    base = "http://127.0.0.1:" + server.port();
  }

  @AfterEach
  void stop() {
    server.close();
  }

  HttpResponse<String> send(String path, String body, String cookie, String csrf) throws Exception {
    var b = HttpRequest.newBuilder(URI.create(base + path));
    if (cookie != null) b.header("Cookie", cookie);
    if (csrf != null) b.header("X-CSRF-Token", csrf);
    if (body != null)
      b.header("X-Requested-With", "Damumed")
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(body));
    return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void unauthenticatedStateIsDenied() throws Exception {
    assertEquals(401, send("/api/state", null, null, null).statusCode());
  }

  @Test
  void missingCsrfCannotCreateAppointment() throws Exception {
    var r =
        send("/api/login", "{\"login\":\"patient\",\"password\":\"" + PASSWORD + "\"}", null, null);
    String cookie = r.headers().firstValue("set-cookie").orElseThrow().split(";")[0];
    assertEquals(403, send("/api/appointments", "{}", cookie, null).statusCode());
  }

  @Test
  void stateNeverExposesHashesOrOtherPatients() throws Exception {
    var r =
        send("/api/login", "{\"login\":\"patient\",\"password\":\"" + PASSWORD + "\"}", null, null);
    String cookie = r.headers().firstValue("set-cookie").orElseThrow().split(";")[0];
    var state = send("/api/state", null, cookie, null);
    assertEquals(200, state.statusCode());
    assertFalse(state.body().contains("passwordHash"));
    assertFalse(state.body().contains(HASH));
    assertFalse(state.body().contains("Басқа пациент"));
    assertTrue(r.headers().firstValue("set-cookie").orElseThrow().contains("HttpOnly"));
  }

  @Test
  void noCustomHeaderAndCrossOriginAreRejected() throws Exception {
    var r =
        client.send(
            HttpRequest.newBuilder(URI.create(base + "/api/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertEquals(403, r.statusCode());
    var foreign =
        client.send(
            HttpRequest.newBuilder(URI.create(base + "/api/login"))
                .header("X-Requested-With", "Damumed")
                .header("Content-Type", "application/json")
                .header("Origin", "https://example.com")
                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertEquals(403, foreign.statusCode());
  }
}
