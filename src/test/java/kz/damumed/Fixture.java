package kz.damumed;

import java.nio.file.*;
import java.time.*;
import kz.damumed.model.*;
import kz.damumed.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

abstract class Fixture {
  @TempDir Path temp;
  Clinic clinic;
  User admin, doctor, otherDoctor, patient, otherPatient;
  static final String PASSWORD = "CorrectPassword123!";
  static final String HASH = new PasswordHasher().hash(PASSWORD);
  static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-11-16T03:00:00Z"), ZoneId.of("Asia/Qyzylorda"));

  @BeforeEach
  void setup() {
    clinic = new Clinic(temp, CLOCK);
    clinic.db.tx(
        c -> {
          admin = clinic.users.create(c, "Әкімші", "admin", HASH, Role.ADMIN, null);
          doctor =
              clinic.users.create(c, "Дәрігер", "doctor", HASH, Role.DOCTOR, Specialty.THERAPIST);
          otherDoctor =
              clinic.users.create(
                  c, "Басқа дәрігер", "otherdoctor", HASH, Role.DOCTOR, Specialty.CARDIOLOGIST);
          patient = clinic.users.create(c, "Пациент", "patient", HASH, Role.PATIENT, null);
          otherPatient =
              clinic.users.create(c, "Басқа пациент", "otherpatient", HASH, Role.PATIENT, null);
          return null;
        });
    clinic.booking.addSchedule(admin, doctor.id(), "2026-11-16", "09:00", "12:00", 30);
    clinic.booking.addSchedule(admin, otherDoctor.id(), "2026-11-16", "09:00", "12:00", 30);
  }

  @AfterEach
  void cleanup() {
    clinic.close();
  }

  Appointment book(User p, String time) {
    return clinic.booking.book(p, p.id(), doctor.id(), "2026-11-16T" + time);
  }

  Appointment serving() {
    Appointment a = book(patient, "09:00");
    clinic.queue.enqueue(patient, a.id());
    clinic.queue.nextPatient(doctor);
    return a;
  }

  static void denied(int status, Runnable action) {
    AppException e = Assertions.assertThrows(AppException.class, action::run);
    Assertions.assertEquals(status, e.status);
  }
}
