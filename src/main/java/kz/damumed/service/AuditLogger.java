package kz.damumed.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import kz.damumed.dao.Database;

public final class AuditLogger {
  private final Database db;
  private final Path file;

  public AuditLogger(Database db, Path file) {
    this.db = db;
    this.file = file;
  }

  public void log(Connection c, String action, long actor, long target) throws SQLException {
    Database.insert(
        c,
        "INSERT INTO audit_events(event_time,action,actor_id,target_id) VALUES(?,?,?,?)",
        Instant.now().toString(),
        action,
        actor,
        target);
  }

  public List<Map<String, Object>> entries() {
    return db.read(
        c -> {
          var list = new ArrayList<Map<String, Object>>();
          try (var s = c.createStatement();
              var r = s.executeQuery("SELECT * FROM audit_events ORDER BY id DESC LIMIT 100")) {
            while (r.next())
              list.add(
                  Map.of(
                      "id",
                      r.getLong("id"),
                      "time",
                      r.getString("event_time"),
                      "action",
                      r.getString("action"),
                      "actorId",
                      r.getLong("actor_id"),
                      "targetId",
                      r.getLong("target_id")));
          }
          return list;
        });
  }

  // SQLite is the durable outbox. Rebuild atomically to recover from shutdown between commit and
  // file write.
  public synchronized void flush() {
    String content =
        db.read(
            c -> {
              StringBuilder out = new StringBuilder();
              try (var s = c.createStatement();
                  var r = s.executeQuery("SELECT * FROM audit_events ORDER BY id")) {
                while (r.next())
                  out.append(r.getString("event_time"))
                      .append(" | ")
                      .append(r.getString("action"))
                      .append(" | user_")
                      .append(r.getLong("actor_id"))
                      .append(" | target_")
                      .append(r.getLong("target_id"))
                      .append('\n');
              }
              return out.toString();
            });
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
      Files.writeString(tmp, content, StandardCharsets.UTF_8);
      try {
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException e) {
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Audit file write failed; events remain in SQLite", e);
    }
  }
}
