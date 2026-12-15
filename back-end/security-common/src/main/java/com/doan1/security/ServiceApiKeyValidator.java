package com.doan1.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class ServiceApiKeyValidator {
  private ServiceApiKeyValidator() {}

  public static boolean isConfigured(String expectedKey, int minimumBytes) {
    return expectedKey != null
        && !expectedKey.isBlank()
        && expectedKey.getBytes(StandardCharsets.UTF_8).length >= minimumBytes;
  }

  public static boolean matches(String expectedKey, String providedKey) {
    if (!isConfigured(expectedKey, 1) || providedKey == null || providedKey.isBlank()) {
      return false;
    }

    return MessageDigest.isEqual(
        expectedKey.getBytes(StandardCharsets.UTF_8),
        providedKey.getBytes(StandardCharsets.UTF_8));
  }
}
