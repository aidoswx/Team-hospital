package kz.damumed.dao;

import java.nio.file.*;
import java.sql.*;
import kz.damumed.service.AppException;

public final class Database {
  private final String url;

  public Database(Path file) {
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Class.forName("org.sqlite.JDBC");
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
    url = "jdbc:sqlite:" + file.toAbsolutePath();
    read(
        c -> {
          try (var s = c.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
          }
          return null;
        });
    tx(
        c -> {
          try (var in = Database.class.getResourceAsStream("/schema.sql")) {
            String schema = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            try (var s = c.createStatement()) {
              for (String sql : schema.split(";")) {
                if (!sql.isBlank()) s.execute(sql);
              }
            }
          }
          return null;
        });
  }

  public Connection connect() throws SQLException {
    Connection c = DriverManager.getConnection(url);
    try (var s = c.createStatement()) {
      s.execute("PRAGMA foreign_keys=ON");
      s.execute("PRAGMA busy_timeout=10000");
    }
    return c;
  }

  @FunctionalInterface
  public interface Work<T> {
    T apply(Connection c) throws Exception;
  }

  public <T> T read(Work<T> work) {
    try (var c = connect()) {
      return work.apply(c);
    } catch (AppException e) {
      throw e;
    } catch (Exception e) {
      throw new IllegalStateException("Database read failed", e);
    }
  }

  // A write lock is acquired before reads, including across independent JDBC connections.
  public synchronized <T> T tx(Work<T> work) {
    try (var c = connect();
        var s = c.createStatement()) {
      s.execute("BEGIN IMMEDIATE");
      try {
        T value = work.apply(c);
        s.execute("COMMIT");
        return value;
      } catch (Exception e) {
        s.execute("ROLLBACK");
        if (e instanceof AppException a) throw a;
        if (e instanceof SQLException sql && sql.getErrorCode() == 19)
          throw new AppException(409, "Бұл жазба бар немесе таңдалған уақыт бос емес.");
        throw new IllegalStateException("Database transaction failed", e);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Database connection failed", e);
    }
  }

  public static long insert(Connection c, String sql, Object... args) throws SQLException {
    try (var p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
      bind(p, args);
      p.executeUpdate();
      try (var r = p.getGeneratedKeys()) {
        if (r.next()) return r.getLong(1);
      }
      throw new SQLException("Missing generated key");
    }
  }

  public static int update(Connection c, String sql, Object... args) throws SQLException {
    try (var p = c.prepareStatement(sql)) {
      bind(p, args);
      return p.executeUpdate();
    }
  }

  public static void bind(PreparedStatement p, Object... args) throws SQLException {
    for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
  }
}
