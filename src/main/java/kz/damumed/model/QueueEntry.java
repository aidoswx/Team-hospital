package kz.damumed.model;

public record QueueEntry(
    long id,
    long appointmentId,
    long patientId,
    long doctorId,
    UrgencyLevel urgency,
    String arrivedAt,
    QueueState state)
    implements Identifiable {}
