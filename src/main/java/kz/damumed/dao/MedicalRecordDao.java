package kz.damumed.dao;

import java.sql.*;
import java.util.*;
import kz.damumed.model.*;

public final class MedicalRecordDao extends JdbcRepository<MedicalVisit> {
  public MedicalRecordDao(Database db) {
    super(db, "medical_visits");
  }

  protected MedicalVisit map(ResultSet r) throws SQLException {
    return new MedicalVisit(
        r.getLong("id"),
        r.getLong("patient_id"),
        r.getLong("doctor_id"),
        r.getLong("appointment_id"),
        r.getString("visit_date"),
        r.getString("diagnosis"),
        r.getString("treatment"));
  }

  public MedicalRecord record(long patientId) {
    return new MedicalRecord(
        patientId,
        db.read(
            c ->
                query(
                    c,
                    "SELECT * FROM medical_visits WHERE patient_id=? ORDER BY visit_date DESC,id"
                        + " DESC",
                    patientId)));
  }
}
