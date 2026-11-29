package kz.damumed.dao;

import java.sql.*;
import java.util.*;
import kz.damumed.model.*;

public final class AppointmentDao extends JdbcRepository<Appointment> {
  public AppointmentDao(Database db) {
    super(db, "appointments");
  }

  protected Appointment map(ResultSet r) throws SQLException {
    return new Appointment(
        r.getLong("id"),
        r.getLong("patient_id"),
        r.getLong("doctor_id"),
        r.getString("date_time"),
        AppointmentStatus.valueOf(r.getString("status")));
  }

  public List<String> slots(long doctorId) {
    return db.read(
        c -> {
          var result = new ArrayList<String>();
          try (var p =
              c.prepareStatement(
                  "SELECT s.slot FROM schedules s WHERE doctor_id=? AND NOT EXISTS(SELECT 1 FROM"
                      + " appointments a WHERE a.doctor_id=s.doctor_id AND a.date_time=s.slot AND"
                      + " a.status<>'CANCELLED') ORDER BY slot")) {
            p.setLong(1, doctorId);
            try (var r = p.executeQuery()) {
              while (r.next()) result.add(r.getString(1));
            }
          }
          return result;
        });
  }
}
