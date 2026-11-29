package kz.damumed.service;

import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class PasswordHasher {
  private static final int ITERATIONS = 600_000;
  private static final SecureRandom RANDOM = new SecureRandom();

  public String hash(String password) {
    Checks.require(
        password != null && password.length() >= 10 && password.length() <= 128,
        400,
        "Құпиясөз 10–128 таңба болуы керек.");
    byte[] salt = new byte[16];
    RANDOM.nextBytes(salt);
    return ITERATIONS
        + ":"
        + Base64.getEncoder().encodeToString(salt)
        + ":"
        + Base64.getEncoder().encodeToString(derive(password, salt, ITERATIONS));
  }

  public boolean verify(String password, String encoded) {
    if (password == null || password.length() > 128 || encoded == null) return false;
    try {
      String[] parts = encoded.split(":");
      int iterations = Integer.parseInt(parts[0]);
      if (iterations < ITERATIONS || iterations > 2_000_000) return false;
      return MessageDigest.isEqual(
          Base64.getDecoder().decode(parts[2]),
          derive(password, Base64.getDecoder().decode(parts[1]), iterations));
    } catch (RuntimeException e) {
      return false;
    }
  }

  private byte[] derive(String password, byte[] salt, int iterations) {
    PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    } finally {
      spec.clearPassword();
    }
  }
}
