package kz.damumed.service;

import java.sql.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import kz.damumed.dao.*;
import kz.damumed.model.*;

public final class QueueService {
  private final Database db;
  private final AppointmentDao appointments;
  private final AuditLogger audit;
  private final Clock clock;

  public QueueService(Database db, AppointmentDao appointments, AuditLogger audit, Clock clock) {
    this.db = db;
    this.appointments = appointments;
    this.audit = audit;
    this.clock = clock;
  }

  public QueueEntry enqueue(User actor, long appointmentId) {
    return db.tx(
        c -> {
          Appointment a =
              appointments
                  .findById(c, appointmentId)
                  .orElseThrow(() -> new AppException(404, "Жазылу табылмады."));
          Checks.require(
              actor.role() == Role.ADMIN
                  || actor.role() == Role.PATIENT && actor.id() == a.patientId(),
              403,
              "Кезекке қосуға рұқсат жоқ.");
          Checks.require(
              a.status() == AppointmentStatus.BOOKED,
              409,
              "Пациент кезекте немесе қабылдау жабылған.");
          Checks.require(
              LocalDateTime.parse(a.dateTime()).toLocalDate().equals(LocalDate.now(clock)),
              400,
              "Кезекке тек қабылдау күні қосылуға болады.");
          String arrived =
              DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSSSSSSS")
                  .format(LocalDateTime.now(clock));
          long id =
              Database.insert(
                  c,
                  "INSERT INTO queue_entries(appointment_id,patient_id,doctor_id,arrived_at,state)"
                      + " VALUES(?,?,?,?,'WAITING')",
                  a.id(),
                  a.patientId(),
                  a.doctorId(),
                  arrived);
          Database.update(c, "UPDATE appointments SET status='WAITING' WHERE id=?", a.id());
          audit.log(c, "QUEUE_JOINED", actor.id(), id);
          return new QueueEntry(
              id,
              a.id(),
              a.patientId(),
              a.doctorId(),
              UrgencyLevel.KARAPAYIM,
              arrived,
              QueueState.WAITING);
        });
  }

  public void triage(User doctor, long entryId, UrgencyLevel urgency) {
    Checks.role(doctor, Role.DOCTOR);
    db.tx(
        c -> {
          Checks.require(
              Database.update(
                      c,
                      "UPDATE queue_entries SET urgency=? WHERE id=? AND doctor_id=? AND"
                          + " state='WAITING'",
                      urgency.name(),
                      entryId,
                      doctor.id())
                  == 1,
              403,
              "Өзіңіздің күтіп тұрған пациентіңізді таңдаңыз.");
          audit.log(c, "URGENCY_CHANGED", doctor.id(), entryId);
          return null;
        });
  }

  public Optional<QueueEntry> nextPatient(User doctor) {
    Checks.role(doctor, Role.DOCTOR);
    return db.tx(
        c -> {
          List<QueueEntry> all = load(c, doctor.id());
          Checks.require(
              all.stream().noneMatch(e -> e.state() == QueueState.SERVING),
              409,
              "Алдымен ағымдағы қабылдауды аяқтаңыз.");
          PriorityQueue<QueueEntry> tickets = new PriorityQueue<>(new QueueComparator());
          all.stream().filter(e -> e.state() == QueueState.WAITING).forEach(tickets::offer);
          QueueEntry next = tickets.poll();
          if (next == null) return Optional.empty();
          Database.update(
              c,
              "UPDATE queue_entries SET state='SERVING' WHERE id=? AND state='WAITING'",
              next.id());
          Database.update(
              c, "UPDATE appointments SET status='IN_PROGRESS' WHERE id=?", next.appointmentId());
          audit.log(c, "PATIENT_CALLED", doctor.id(), next.id());
          return Optional.of(
              new QueueEntry(
                  next.id(),
                  next.appointmentId(),
                  next.patientId(),
                  next.doctorId(),
                  next.urgency(),
                  next.arrivedAt(),
                  QueueState.SERVING));
        });
  }

  public List<QueueEntry> list(long doctorId) {
    return db.read(c -> load(c, doctorId)).stream()
        .sorted(
            Comparator.comparing((QueueEntry e) -> e.state() != QueueState.SERVING)
                .thenComparing(new QueueComparator()))
        .toList();
  }

  private List<QueueEntry> load(Connection c, long doctorId) throws SQLException {
    List<QueueEntry> result = new ArrayList<>();
    try (var p = c.prepareStatement("SELECT * FROM queue_entries WHERE doctor_id=?")) {
      p.setLong(1, doctorId);
      try (var r = p.executeQuery()) {
        while (r.next())
          result.add(
              new QueueEntry(
                  r.getLong("id"),
                  r.getLong("appointment_id"),
                  r.getLong("patient_id"),
                  r.getLong("doctor_id"),
                  UrgencyLevel.valueOf(r.getString("urgency")),
                  r.getString("arrived_at"),
                  QueueState.valueOf(r.getString("state"))));
      }
    }
    return result;
  }
}
