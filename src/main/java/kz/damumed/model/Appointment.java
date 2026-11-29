package kz.damumed.model;

public record Appointment(
    long id, long patientId, long doctorId, String dateTime, AppointmentStatus status)
    implements Identifiable {}
