package kz.damumed;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import kz.damumed.web.WebServer;

public final class Main {
  public static void main(String[] args) throws Exception {
    boolean demo = Arrays.asList(args).contains("--demo");
    int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
    Path data =
        Path.of(System.getenv().getOrDefault("DAMUMED_DATA", demo ? "data/demo" : "data/clinic"));
    Clinic clinic = new Clinic(data, Clock.system(ZoneId.of("Asia/Qyzylorda")));
    clinic.bootstrap(demo, System.getenv("DAMUMED_ADMIN_PASSWORD"));
    clinic.startMaintenance();
    WebServer server = new WebServer(clinic, port, demo);
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  server.close();
                  clinic.close();
                }));
    server.start();
    System.out.println("Damumed: http://127.0.0.1:" + server.port());
    if (demo)
      System.out.println("Demo accounts: patient / doctor / admin | password: DemoPass2026!");
  }
}
