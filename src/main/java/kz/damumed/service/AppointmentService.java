package kz.damumed.service;

import java.sql.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import kz.damumed.dao.*;
import kz.damumed.model.*;

public final class AppointmentService {
  public static final DateTimeFormatter SLOT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
  private final Database db;
  private final UserDao users;
  private final AppointmentDao appointments;
  private final AuditLogger audit;
  private final Clock clock;

  public AppointmentService(
      Database db, UserDao users, AppointmentDao appointments, AuditLogger audit, Clock clock) {
    this.db = db;
    this.users = users;
    this.appointments = appointments;
    this.audit = audit;
    this.clock = clock;
  }

  public Appointment book(User actor, long patientId, long doctorId, String slot) {
    Checks.require(
        actor.active()
            && (actor.role() == Role.ADMIN
                || actor.role() == Role.PATIENT && actor.id() == patientId),
        403,
        "Жазылуға рұқсат жоқ.");
    LocalDateTime date = parseSlot(slot);
    Checks.require(date.isAfter(LocalDateTime.now(clock)), 400, "Өткен уақытқа жазылуға болмайды.");
    String canonical = date.format(SLOT);
    return db.tx(
        c -> {
          User patient =
              users
                  .findById(c, patientId)
                  .orElseThrow(() -> new AppException(404, "Пациент табылмады."));
          User doctor =
              users
                  .findById(c, doctorId)
                  .orElseThrow(() -> new AppException(404, "Дәрігер табылмады."));
          Checks.require(
              patient.active()
                  && patient.role() == Role.PATIENT
                  && doctor.active()
                  && doctor.role() == Role.DOCTOR,
              400,
              "Белсенді пациент пен дәрігерді таңдаңыз.");
          try (var p = c.prepareStatement("SELECT 1 FROM schedules WHERE doctor_id=? AND slot=?")) {
            Database.bind(p, doctorId, canonical);
            try (var r = p.executeQuery()) {
              Checks.require(r.next(), 409, "Бұл уақыт дәрігер кестесінде жоқ.");
            }
          }
          long id =
              Database.insert(
                  c,
                  "INSERT INTO appointments(patient_id,doctor_id,date_time,status)"
                      + " VALUES(?,?,?,'BOOKED')",
                  patientId,
                  doctorId,
                  canonical);
          Database.update(
              c,
              "INSERT OR IGNORE INTO record_grants(patient_id,doctor_id) VALUES(?,?)",
              patientId,
              doctorId);
          audit.log(c, "APPOINTMENT_CREATED", actor.id(), id);
          return appointments.findById(c, id).orElseThrow();
        });
  }

  public void cancel(User actor, long id) {
    db.tx(
        c -> {
          Appointment a =
              appointments
                  .findById(c, id)
                  .orElseThrow(() -> new AppException(404, "Жазылу табылмады."));
          Checks.require(
              actor.role() == Role.ADMIN
                  || actor.role() == Role.PATIENT && actor.id() == a.patientId(),
              403,
              "Басқа пациенттің жазылуын өзгерте алмайсыз.");
          Checks.require(
              a.status() == AppointmentStatus.BOOKED || a.status() == AppointmentStatus.WAITING,
              409,
              "Бұл қабылдауды тоқтатуға болмайды.");
          Database.update(c, "DELETE FROM queue_entries WHERE appointment_id=?", id);
          Database.update(c, "UPDATE appointments SET status='CANCELLED' WHERE id=?", id);
          Database.update(
              c,
              "DELETE FROM record_grants WHERE patient_id=? AND doctor_id=? AND NOT EXISTS(SELECT 1"
                  + " FROM appointments WHERE patient_id=? AND doctor_id=? AND"
                  + " status<>'CANCELLED')",
              a.patientId(),
              a.doctorId(),
              a.patientId(),
              a.doctorId());
          audit.log(c, "APPOINTMENT_CANCELLED", actor.id(), id);
          return null;
        });
  }

  public List<Appointment> visible(User actor) {
    return appointments.findAll().stream()
        .filter(
            a ->
                actor.role() == Role.ADMIN
                    || actor.role() == Role.PATIENT && a.patientId() == actor.id()
                    || actor.role() == Role.DOCTOR && a.doctorId() == actor.id())
        .toList();
  }

  public void addSchedule(
      User actor, long doctorId, String date, String from, String to, int step) {
    Checks.role(actor, Role.ADMIN);
    Checks.require(step >= 10 && step <= 120, 400, "Қабылдау ұзақтығы 10–120 минут.");
    LocalDate day;
    LocalTime start, end;
    try {
      day = LocalDate.parse(date);
      start = LocalTime.parse(from);
      end = LocalTime.parse(to);
    } catch (Exception e) {
      throw new AppException(400, "Күн немесе уақыт қате.");
    }
    Checks.require(
        !day.isBefore(LocalDate.now(clock))
            && !day.isAfter(LocalDate.now(clock).plusYears(1))
            && end.isAfter(start),
        400,
        "Күн мен уақыт аралығын тексеріңіз.");
    List<String> slots = new ArrayList<>();
    for (LocalDateTime t = day.atTime(start);
        !t.plusMinutes(step).isAfter(day.atTime(end));
        t = t.plusMinutes(step)) {
      if (t.isAfter(LocalDateTime.now(clock))) slots.add(t.format(SLOT));
    }
    Checks.require(!slots.isEmpty(), 400, "Бұл аралықта болашақ бос уақыт жоқ.");
    db.tx(
        c -> {
          User doctor =
              users
                  .findById(c, doctorId)
                  .orElseThrow(() -> new AppException(404, "Дәрігер табылмады."));
          Checks.require(
              doctor.role() == Role.DOCTOR && doctor.active(), 400, "Белсенді дәрігерді таңдаңыз.");
          for (String slot : slots)
            Database.update(
                c, "INSERT OR IGNORE INTO schedules(doctor_id,slot) VALUES(?,?)", doctorId, slot);
          audit.log(c, "SCHEDULE_UPDATED", actor.id(), doctorId);
          return null;
        });
  }

  public void removeSlot(User actor, long doctorId, String slot) {
    Checks.role(actor, Role.ADMIN);
    db.tx(
        c -> {
          try (var p =
              c.prepareStatement(
                  "SELECT 1 FROM appointments WHERE doctor_id=? AND date_time=? AND"
                      + " status<>'CANCELLED'")) {
            Database.bind(p, doctorId, slot);
            try (var r = p.executeQuery()) {
              Checks.require(!r.next(), 409, "Бұл уақытқа пациент жазылған.");
            }
          }
          Checks.require(
              Database.update(
                      c, "DELETE FROM schedules WHERE doctor_id=? AND slot=?", doctorId, slot)
                  == 1,
              404,
              "Уақыт табылмады.");
          audit.log(c, "SCHEDULE_SLOT_REMOVED", actor.id(), doctorId);
          return null;
        });
  }

  public Schedule available(long doctorId) {
    return new Schedule(
        doctorId,
        appointments.slots(doctorId).stream()
            .filter(s -> parseSlot(s).isAfter(LocalDateTime.now(clock)))
            .toList());
  }

  private static LocalDateTime parseSlot(String value) {
    try {
      LocalDateTime d = LocalDateTime.parse(value);
      Checks.require(
          d.getSecond() == 0 && d.getNano() == 0, 400, "Минутқа дейінгі уақытты таңдаңыз.");
      return d;
    } catch (AppException e) {
      throw e;
    } catch (Exception e) {
      throw new AppException(400, "Уақыт пішімі қате.");
    }
  }
}
