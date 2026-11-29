package kz.damumed;

import static org.junit.jupiter.api.Assertions.*;

import kz.damumed.model.*;
import kz.damumed.service.*;
import org.junit.jupiter.api.Test;

class UsersTest extends Fixture {
  @Test
  void onlyAdminChangesDoctorSpecialty() {
    denied(403, () -> clinic.auth.setSpecialty(patient, doctor.id(), Specialty.NEUROLOGIST));
    clinic.auth.setSpecialty(admin, doctor.id(), Specialty.NEUROLOGIST);
    assertEquals(
        Specialty.NEUROLOGIST,
        ((Doctor) clinic.users.findById(doctor.id()).orElseThrow()).specialty());
  }

  @Test
  void passwordHashHasRandomSaltAndRejectsWrongPassword() {
    var h = new PasswordHasher();
    String a = h.hash(PASSWORD), b = h.hash(PASSWORD);
    assertNotEquals(a, b);
    assertFalse(a.contains(PASSWORD));
    assertTrue(h.verify(PASSWORD, a));
    assertFalse(h.verify("incorrect", a));
  }

  @Test
  void loginAndLogoutInvalidateSession() {
    var s = clinic.auth.login("patient", PASSWORD);
    assertEquals(patient.id(), clinic.auth.user(clinic.auth.session(s.token())).id());
    clinic.auth.logout(s.token());
    denied(401, () -> clinic.auth.session(s.token()));
  }

  @Test
  void publicRegistrationCannotCreateDoctorOrAdmin() {
    denied(403, () -> clinic.auth.register(null, "Bad", "evil", PASSWORD, Role.ADMIN, null));
    denied(
        403,
        () ->
            clinic.auth.register(null, "Bad", "evil", PASSWORD, Role.DOCTOR, Specialty.THERAPIST));
  }

  @Test
  void patientRegistrationAndDuplicateLogin() {
    User u = clinic.auth.register(null, "Жаңа пациент", "newpatient", PASSWORD, Role.PATIENT, null);
    assertInstanceOf(Patient.class, u);
    denied(
        409, () -> clinic.auth.register(null, "Other", "NEWPATIENT", PASSWORD, Role.PATIENT, null));
  }

  @Test
  void adminCreatesDoctorWithPolymorphicPermissions() {
    User u =
        clinic.auth.register(
            admin, "Жаңа дәрігер", "newdoc", PASSWORD, Role.DOCTOR, Specialty.NEUROLOGIST);
    assertInstanceOf(Doctor.class, u);
    assertTrue(u.permissions().contains("TRIAGE"));
    assertFalse(patient.permissions().contains("TRIAGE"));
  }

  @Test
  void disabledUserSessionIsRevoked() {
    var s = clinic.auth.login("patient", PASSWORD);
    clinic.auth.setActive(admin, patient.id(), false);
    denied(401, () -> clinic.auth.session(s.token()));
    denied(401, () -> clinic.auth.login("patient", PASSWORD));
  }

  @Test
  void wrongPasswordAndSelfDeactivationAreRejected() {
    denied(401, () -> clinic.auth.login("patient", "wrong"));
    denied(400, () -> clinic.auth.setActive(admin, admin.id(), false));
  }
}
