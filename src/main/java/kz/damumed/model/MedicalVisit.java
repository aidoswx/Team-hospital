package kz.damumed.model;

public record MedicalVisit(
    long id,
    long patientId,
    long doctorId,
    long appointmentId,
    String date,
    String diagnosis,
    String treatment)
    implements Identifiable {}
