package kz.damumed;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.concurrent.*;
import kz.damumed.model.*;
import kz.damumed.service.*;
import org.junit.jupiter.api.Test;

class AppointmentsQueueTest extends Fixture {
  @Test
  void independentDatabaseConnectionsStillPreventDoubleBooking() throws Exception {
    var secondDb = new kz.damumed.dao.Database(temp.resolve("damumed.db"));
    var second =
        new AppointmentService(
            secondDb,
            new kz.damumed.dao.UserDao(secondDb),
            new kz.damumed.dao.AppointmentDao(secondDb),
            clinic.audit,
            CLOCK);
    var pool = Executors.newFixedThreadPool(2);
    var start = new CountDownLatch(1);
    try {
      var a =
          pool.submit(
              () -> {
                start.await();
                try {
                  book(patient, "09:00");
                  return 1;
                } catch (AppException e) {
                  assertEquals(409, e.status);
                  return 0;
                }
              });
      var b =
          pool.submit(
              () -> {
                start.await();
                try {
                  second.book(otherPatient, otherPatient.id(), doctor.id(), "2026-11-16T09:00");
                  return 1;
                } catch (AppException e) {
                  assertEquals(409, e.status);
                  return 0;
                }
              });
      start.countDown();
      assertEquals(1, a.get(10, TimeUnit.SECONDS) + b.get(10, TimeUnit.SECONDS));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void simultaneousCallsDoNotServeTwoPatients() throws Exception {
    clinic.queue.enqueue(patient, book(patient, "09:00").id());
    clinic.queue.enqueue(otherPatient, book(otherPatient, "09:30").id());
    var pool = Executors.newFixedThreadPool(2);
    try {
      var results =
          pool.invokeAll(
              List.<Callable<Integer>>of(
                  () -> {
                    try {
                      return clinic.queue.nextPatient(doctor).isPresent() ? 1 : 0;
                    } catch (AppException e) {
                      assertEquals(409, e.status);
                      return 0;
                    }
                  },
                  () -> {
                    try {
                      return clinic.queue.nextPatient(doctor).isPresent() ? 1 : 0;
                    } catch (AppException e) {
                      assertEquals(409, e.status);
                      return 0;
                    }
                  }));
      assertEquals(1, results.get(0).get() + results.get(1).get());
      assertEquals(
          1,
          clinic.queue.list(doctor.id()).stream()
              .filter(q -> q.state() == QueueState.SERVING)
              .count());
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void bookingReservesSlotAndCancellationReleasesIt() {
    var a = book(patient, "09:00");
    denied(409, () -> book(otherPatient, "09:00"));
    clinic.booking.cancel(patient, a.id());
    assertNotNull(book(otherPatient, "09:00"));
  }

  @Test
  void cannotBookForOtherPatientOrOutsideSchedule() {
    denied(
        403,
        () -> clinic.booking.book(patient, otherPatient.id(), doctor.id(), "2026-11-16T09:00"));
    denied(409, () -> book(patient, "12:30"));
    denied(400, () -> book(patient, "07:00"));
  }

  @Test
  void concurrentBookingsHaveExactlyOneWinner() throws Exception {
    var pool = Executors.newFixedThreadPool(2);
    try {
      var start = new CountDownLatch(1);
      var jobs =
          List.<Callable<Boolean>>of(
              () -> {
                start.await();
                try {
                  book(patient, "09:00");
                  return true;
                } catch (AppException e) {
                  assertEquals(409, e.status);
                  return false;
                }
              },
              () -> {
                start.await();
                try {
                  book(otherPatient, "09:00");
                  return true;
                } catch (AppException e) {
                  assertEquals(409, e.status);
                  return false;
                }
              });
      List<Future<Boolean>> results = new ArrayList<>();
      for (var job : jobs) results.add(pool.submit(job));
      start.countDown();
      int won = 0;
      for (var f : results) if (f.get(10, TimeUnit.SECONDS)) won++;
      assertEquals(1, won);
      assertEquals(1, clinic.appointments.findAll().size());
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void patientCannotBookTwoDoctorsAtSameTime() {
    book(patient, "09:00");
    denied(
        409,
        () -> clinic.booking.book(patient, patient.id(), otherDoctor.id(), "2026-11-16T09:00"));
  }

  @Test
  void urgentGoesFirstAndTiesStayStable() {
    var a = book(patient, "09:00");
    var b = book(otherPatient, "09:30");
    var q1 = clinic.queue.enqueue(patient, a.id());
    var q2 = clinic.queue.enqueue(otherPatient, b.id());
    assertEquals(q1.id(), clinic.queue.list(doctor.id()).get(0).id());
    clinic.queue.triage(doctor, q2.id(), UrgencyLevel.SHUGYL);
    assertEquals(q2.id(), clinic.queue.nextPatient(doctor).orElseThrow().id());
    denied(409, () -> clinic.queue.nextPatient(doctor));
  }

  @Test
  void urgencyCanOnlyBeSetByAssignedDoctor() {
    var q = clinic.queue.enqueue(patient, book(patient, "09:00").id());
    denied(403, () -> clinic.queue.triage(patient, q.id(), UrgencyLevel.SHUGYL));
    denied(403, () -> clinic.queue.triage(admin, q.id(), UrgencyLevel.SHUGYL));
    denied(403, () -> clinic.queue.triage(otherDoctor, q.id(), UrgencyLevel.SHUGYL));
  }

  @Test
  void queueSurvivesNewServiceInstance() {
    var q = clinic.queue.enqueue(patient, book(patient, "09:00").id());
    var restored = new QueueService(clinic.db, clinic.appointments, clinic.audit, CLOCK);
    assertEquals(q.id(), restored.nextPatient(doctor).orElseThrow().id());
  }

  @Test
  void duplicateAndFutureCheckInRejected() {
    var a = book(patient, "09:00");
    clinic.queue.enqueue(patient, a.id());
    denied(409, () -> clinic.queue.enqueue(patient, a.id()));
    clinic.booking.addSchedule(admin, doctor.id(), "2026-11-17", "09:00", "10:00", 30);
    var b = clinic.booking.book(otherPatient, otherPatient.id(), doctor.id(), "2026-11-17T09:00");
    denied(400, () -> clinic.queue.enqueue(otherPatient, b.id()));
  }

  @Test
  void bookedScheduleCannotBeRemoved() {
    book(patient, "09:00");
    denied(409, () -> clinic.booking.removeSlot(admin, doctor.id(), "2026-11-16T09:00"));
    denied(
        403,
        () -> clinic.booking.addSchedule(patient, doctor.id(), "2026-11-17", "09:00", "10:00", 30));
  }

  @Test
  void comparatorBreaksEqualTimestampById() {
    var q1 =
        new QueueEntry(1, 1, 1, 1, UrgencyLevel.KARAPAYIM, "2026-11-16T09:00", QueueState.WAITING);
    var q2 = new QueueEntry(2, 2, 2, 1, UrgencyLevel.KARAPAYIM, q1.arrivedAt(), QueueState.WAITING);
    PriorityQueue<QueueEntry> q = new PriorityQueue<>(new QueueComparator());
    q.add(q2);
    q.add(q1);
    assertEquals(q1, q.poll());
  }
}
