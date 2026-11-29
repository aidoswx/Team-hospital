package kz.damumed.service;

import java.time.*;
import kz.damumed.dao.*;
import kz.damumed.model.*;

public final class MedicalRecordService {
  private final Database db;
  private final AppointmentDao appointments;
  private final MedicalRecordDao records;
  private final AuditLogger audit;
  private final Clock clock;

  public MedicalRecordService(
      Database db,
      AppointmentDao appointments,
      MedicalRecordDao records,
      AuditLogger audit,
      Clock clock) {
    this.db = db;
    this.appointments = appointments;
    this.records = records;
    this.audit = audit;
    this.clock = clock;
  }

  public MedicalRecord read(User actor, long patientId) {
    boolean allowed = actor.role() == Role.PATIENT && actor.id() == patientId;
    if (actor.role() == Role.DOCTOR)
      allowed =
          db.read(
              c -> {
                try (var p =
                    c.prepareStatement(
                        "SELECT 1 FROM record_grants WHERE patient_id=? AND doctor_id=?")) {
                  Database.bind(p, patientId, actor.id());
                  try (var r = p.executeQuery()) {
                    return r.next();
                  }
                }
              });
    Checks.require(allowed, 403, "Бұл медициналық картаға рұқсат жоқ.");
    db.tx(
        c -> {
          audit.log(c, "RECORD_VIEWED", actor.id(), patientId);
          return null;
        });
    return records.record(patientId);
  }

  public void complete(User actor, long appointmentId, String diagnosis, String treatment) {
    Checks.role(actor, Role.DOCTOR);
    String d = Checks.text(diagnosis, 2, 2000), t = Checks.text(treatment, 2, 4000);
    db.tx(
        c -> {
          Appointment a =
              appointments
                  .findById(c, appointmentId)
                  .orElseThrow(() -> new AppException(404, "Қабылдау табылмады."));
          Checks.require(a.doctorId() == actor.id(), 403, "Бұл пациент басқа дәрігерге жазылған.");
          Checks.require(
              a.status() == AppointmentStatus.IN_PROGRESS,
              409,
              "Пациентті алдымен қабылдауға шақырыңыз.");
          Database.insert(
              c,
              "INSERT INTO"
                  + " medical_visits(patient_id,doctor_id,appointment_id,visit_date,diagnosis,treatment)"
                  + " VALUES(?,?,?,?,?,?)",
              a.patientId(),
              actor.id(),
              a.id(),
              LocalDateTime.now(clock).toString(),
              d,
              t);
          Database.update(c, "UPDATE appointments SET status='COMPLETED' WHERE id=?", a.id());
          Database.update(c, "DELETE FROM queue_entries WHERE appointment_id=?", a.id());
          audit.log(c, "RECORD_UPDATED", actor.id(), a.patientId());
          return null;
        });
  }
}
