package kz.damumed.dao;

import java.sql.*;
import java.util.*;
import kz.damumed.model.Identifiable;

public abstract class JdbcRepository<T extends Identifiable> implements Repository<T> {
  protected final Database db;
  private final String table;

  protected JdbcRepository(Database db, String table) {
    this.db = db;
    this.table = table;
  }

  protected abstract T map(ResultSet r) throws SQLException;

  protected List<T> query(Connection c, String sql, Object... args) throws SQLException {
    List<T> list = new ArrayList<>();
    try (var p = c.prepareStatement(sql)) {
      Database.bind(p, args);
      try (var r = p.executeQuery()) {
        while (r.next()) list.add(map(r));
      }
    }
    return list;
  }

  public Optional<T> findById(long id) {
    return db.read(c -> findById(c, id));
  }

  public Optional<T> findById(Connection c, long id) throws SQLException {
    return query(c, "SELECT * FROM " + table + " WHERE id=?", id).stream().findFirst();
  }

  public List<T> findAll() {
    return db.read(c -> query(c, "SELECT * FROM " + table + " ORDER BY id"));
  }
}
