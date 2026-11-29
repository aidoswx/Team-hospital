package kz.damumed;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import kz.damumed.model.*;
import org.junit.jupiter.api.Test;

class MedicalRecordsTest extends Fixture {
  @Test
  void transactionRollsBackEarlierWritesWhenLaterStepFails() {
    int before = clinic.users.findAll().size();
    assertThrows(
        IllegalStateException.class,
        () ->
            clinic.db.tx(
                c -> {
                  clinic.users.create(c, "Rollback Patient", "rollback", HASH, Role.PATIENT, null);
                  throw new java.io.IOException("simulated failure");
                }));
    assertEquals(before, clinic.users.findAll().size());
    assertTrue(clinic.users.byLogin("rollback").isEmpty());
  }

  @Test
  void onlyPatientAndGrantedDoctorReadRecord() {
    book(patient, "09:00");
    assertTrue(clinic.records.read(patient, patient.id()).visits().isEmpty());
    assertNotNull(clinic.records.read(doctor, patient.id()));
    denied(403, () -> clinic.records.read(otherPatient, patient.id()));
    denied(403, () -> clinic.records.read(otherDoctor, patient.id()));
    denied(403, () -> clinic.records.read(admin, patient.id()));
  }

  @Test
  void completionWritesVisitAndFinishesQueueAtomically() {
    var a = serving();
    clinic.records.complete(doctor, a.id(), "Оқу диагнозы", "Оқу тағайындауы");
    assertEquals(1, clinic.records.read(patient, patient.id()).visits().size());
    assertEquals(
        AppointmentStatus.COMPLETED, clinic.appointments.findById(a.id()).orElseThrow().status());
    assertTrue(clinic.queue.list(doctor.id()).isEmpty());
  }

  @Test
  void failedCompletionPreservesAppointmentAndQueue() {
    var a = serving();
    denied(400, () -> clinic.records.complete(doctor, a.id(), "", "Ем"));
    assertEquals(
        AppointmentStatus.IN_PROGRESS, clinic.appointments.findById(a.id()).orElseThrow().status());
    assertEquals(1, clinic.queue.list(doctor.id()).size());
    assertEquals(0, clinic.records.read(patient, patient.id()).visits().size());
  }

  @Test
  void anotherDoctorAndPatientCannotWrite() {
    var a = serving();
    denied(403, () -> clinic.records.complete(otherDoctor, a.id(), "Диагноз", "Ем"));
    denied(403, () -> clinic.records.complete(patient, a.id(), "Диагноз", "Ем"));
  }

  @Test
  void completedVisitCannotBeDuplicated() {
    var a = serving();
    clinic.records.complete(doctor, a.id(), "Диагноз", "Ем");
    denied(409, () -> clinic.records.complete(doctor, a.id(), "Диагноз", "Ем"));
    assertEquals(1, clinic.records.read(patient, patient.id()).visits().size());
  }

  @Test
  void cancellingOnlyAppointmentRevokesGrant() {
    var a = book(patient, "09:00");
    clinic.booking.cancel(patient, a.id());
    denied(403, () -> clinic.records.read(doctor, patient.id()));
  }

  @Test
  void auditDoesNotIncludeMedicalContentAndExportIsAdminOnly() throws Exception {
    var a = serving();
    clinic.records.complete(doctor, a.id(), "PRIVATE-DIAGNOSIS", "PRIVATE-TREATMENT");
    clinic.audit.flush();
    String log = Files.readString(temp.resolve("audit.log"));
    assertTrue(log.contains("RECORD_UPDATED"));
    assertFalse(log.contains("PRIVATE"));
    String csv = clinic.reports.csv(admin).get(5, TimeUnit.SECONDS);
    assertTrue(csv.contains("COMPLETED"));
    assertFalse(csv.contains("PRIVATE"));
    denied(403, () -> clinic.reports.csv(patient));
  }
}
