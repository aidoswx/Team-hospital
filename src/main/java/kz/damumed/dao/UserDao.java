package kz.damumed.dao;

import java.sql.*;
import java.util.*;
import kz.damumed.model.*;

public final class UserDao extends JdbcRepository<User> {
  public UserDao(Database db) {
    super(db, "users");
  }

  protected User map(ResultSet r) throws SQLException {
    long id = r.getLong("id");
    String n = r.getString("name"), l = r.getString("login"), h = r.getString("password_hash");
    boolean a = r.getBoolean("active");
    return switch (Role.valueOf(r.getString("role"))) {
      case PATIENT -> new Patient(id, n, l, h, a);
      case ADMIN -> new Admin(id, n, l, h, a);
      case DOCTOR -> new Doctor(id, n, l, h, a, Specialty.valueOf(r.getString("specialty")));
    };
  }

  public Optional<User> byLogin(String login) {
    return db.read(c -> query(c, "SELECT * FROM users WHERE login=?", login).stream().findFirst());
  }

  public User create(
      Connection c, String name, String login, String hash, Role role, Specialty specialty)
      throws SQLException {
    long id =
        Database.insert(
            c,
            "INSERT INTO users(name,login,password_hash,role,specialty) VALUES(?,?,?,?,?)",
            name,
            login,
            hash,
            role.name(),
            specialty == null ? null : specialty.name());
    return findById(c, id).orElseThrow();
  }
}
