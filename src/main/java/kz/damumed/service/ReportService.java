package kz.damumed.service;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import kz.damumed.dao.*;
import kz.damumed.model.*;

public final class ReportService {
  private final AppointmentDao appointments;
  private final Executor executor;

  public ReportService(AppointmentDao appointments, Executor executor) {
    this.appointments = appointments;
    this.executor = executor;
  }

  public Map<String, Object> summary(User actor) {
    Checks.role(actor, Role.ADMIN);
    List<Appointment> all = appointments.findAll();
    Map<String, Long> byStatus =
        all.stream()
            .collect(
                Collectors.groupingBy(a -> a.status().name(), TreeMap::new, Collectors.counting()));
    Map<String, Long> byDoctor =
        all.stream()
            .filter(a -> a.status() != AppointmentStatus.CANCELLED)
            .collect(
                Collectors.groupingBy(
                    a -> Long.toString(a.doctorId()), TreeMap::new, Collectors.counting()));
    long patients = all.stream().map(Appointment::patientId).distinct().count();
    return Map.of(
        "total", all.size(), "patients", patients, "byStatus", byStatus, "byDoctor", byDoctor);
  }

  public CompletableFuture<String> csv(User actor) {
    Checks.role(actor, Role.ADMIN);
    return CompletableFuture.supplyAsync(
        () -> {
          StringBuilder s =
              new StringBuilder("appointment_id,patient_id,doctor_id,date_time,status\r\n");
          appointments.findAll().stream()
              .map(
                  a ->
                      a.id()
                          + ","
                          + a.patientId()
                          + ","
                          + a.doctorId()
                          + ","
                          + a.dateTime()
                          + ","
                          + a.status()
                          + "\r\n")
              .forEach(s::append);
          return s.toString();
        },
        executor);
  }
}
