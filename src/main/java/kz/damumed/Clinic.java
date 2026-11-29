package kz.damumed;

import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import kz.damumed.dao.*;
import kz.damumed.model.*;
import kz.damumed.service.*;

public final class Clinic implements AutoCloseable {
  public final Database db;
  public final UserDao users;
  public final AppointmentDao appointments;
  public final AuditLogger audit;
  public final AuthService auth;
  public final AppointmentService booking;
  public final QueueService queue;
  public final MedicalRecordService records;
  public final ReportService reports;
  public final Clock clock;
  private final ExecutorService reportsExecutor = Executors.newFixedThreadPool(2);
  private final ScheduledExecutorService maintenance = Executors.newSingleThreadScheduledExecutor();

  public Clinic(Path data, Clock clock) {
    this.clock = clock;
    db = new Database(data.resolve("damumed.db"));
    users = new UserDao(db);
    appointments = new AppointmentDao(db);
    audit = new AuditLogger(db, data.resolve("audit.log"));
    auth = new AuthService(db, users, audit);
    booking = new AppointmentService(db, users, appointments, audit, clock);
    queue = new QueueService(db, appointments, audit, clock);
    records = new MedicalRecordService(db, appointments, new MedicalRecordDao(db), audit, clock);
    reports = new ReportService(appointments, reportsExecutor);
  }

  public void startMaintenance() {
    maintenance.scheduleWithFixedDelay(
        () -> {
          try {
            auth.cleanup();
            audit.flush();
          } catch (Exception e) {
            System.err.println("Audit flush failed; data retained in database.");
          }
        },
        0,
        2,
        TimeUnit.SECONDS);
  }

  public void bootstrap(boolean demo, String adminPassword) {
    if (!users.findAll().isEmpty()) return;
    String password = demo ? "DemoPass2026!" : adminPassword;
    Checks.require(password != null, 400, "Set DAMUMED_ADMIN_PASSWORD or start with --demo.");
    String hash = new PasswordHasher().hash(password);
    db.tx(
        c -> {
          User admin = users.create(c, "Жүйе әкімшісі", "admin", hash, Role.ADMIN, null);
          audit.log(c, "SYSTEM_INITIALIZED", admin.id(), admin.id());
          if (demo) {
            User d1 =
                users.create(c, "Аружан Сәрсен", "doctor", hash, Role.DOCTOR, Specialty.THERAPIST);
            User d2 =
                users.create(
                    c, "Ерлан Нұрлан", "cardio", hash, Role.DOCTOR, Specialty.CARDIOLOGIST);
            User d3 =
                users.create(
                    c, "Мадина Омар", "pediatric", hash, Role.DOCTOR, Specialty.PEDIATRICIAN);
            for (String[] p :
                List.of(
                    new String[] {"Мұхамеджан", "patient"},
                    new String[] {"Амир", "amir"},
                    new String[] {"Данияр", "daniyar"},
                    new String[] {"Айдос", "aidos"}))
              users.create(c, p[0], p[1], hash, Role.PATIENT, null);
            for (long id : List.of(d1.id(), d2.id(), d3.id()))
              for (int day = 0; day < 8; day++)
                for (int hour = 9; hour < 18; hour++)
                  for (int minute : List.of(0, 30))
                    Database.update(
                        c,
                        "INSERT OR IGNORE INTO schedules(doctor_id,slot) VALUES(?,?)",
                        id,
                        LocalDate.now(clock)
                            .plusDays(day)
                            .atTime(hour, minute)
                            .format(AppointmentService.SLOT));
            // Four fictional arrivals illustrate the exact example in the supplied project.
          }
          return null;
        });
    if (demo) {
      User doctor = users.byLogin("doctor").orElseThrow();
      db.tx(
          c -> {
            int i = 0;
            for (String login : List.of("patient", "amir", "daniyar", "aidos")) {
              User patient = users.byLogin(login).orElseThrow();
              String slot = LocalDate.now(clock).atTime(9, i * 5).format(AppointmentService.SLOT);
              long id =
                  Database.insert(
                      c,
                      "INSERT INTO appointments(patient_id,doctor_id,date_time,status)"
                          + " VALUES(?,?,?,'WAITING')",
                      patient.id(),
                      doctor.id(),
                      slot);
              Database.update(
                  c,
                  "INSERT OR IGNORE INTO record_grants(patient_id,doctor_id) VALUES(?,?)",
                  patient.id(),
                  doctor.id());
              Database.insert(
                  c,
                  "INSERT INTO"
                      + " queue_entries(appointment_id,patient_id,doctor_id,urgency,arrived_at,state)"
                      + " VALUES(?,?,?,?,?,'WAITING')",
                  id,
                  patient.id(),
                  doctor.id(),
                  login.equals("aidos") ? "SHUGYL" : "KARAPAYIM",
                  slot + ":00.000000000");
              i++;
            }
            audit.log(c, "DEMO_SEEDED", doctor.id(), doctor.id());
            return null;
          });
    }
  }

  public void close() {
    maintenance.shutdownNow();
    reportsExecutor.shutdown();
    try {
      reportsExecutor.awaitTermination(5, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    audit.flush();
  }
}
