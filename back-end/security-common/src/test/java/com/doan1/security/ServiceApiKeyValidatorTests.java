package com.doan1.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ServiceApiKeyValidatorTests {
  private static final String CONFIGURED_KEY = "service-api-key-for-tests-123456";

  @Test
  void acceptsMatchingNonBlankKey() {
    assertTrue(ServiceApiKeyValidator.matches(CONFIGURED_KEY, CONFIGURED_KEY));
  }

  @Test
  void rejectsMissingOrBlankProvidedKey() {
    assertFalse(ServiceApiKeyValidator.matches(CONFIGURED_KEY, null));
    assertFalse(ServiceApiKeyValidator.matches(CONFIGURED_KEY, ""));
    assertFalse(ServiceApiKeyValidator.matches(CONFIGURED_KEY, "   "));
  }

  @Test
  void rejectsMissingOrBlankConfiguredKey() {
    assertFalse(ServiceApiKeyValidator.matches(null, CONFIGURED_KEY));
    assertFalse(ServiceApiKeyValidator.matches("", CONFIGURED_KEY));
    assertFalse(ServiceApiKeyValidator.matches("   ", "   "));
  }

  @Test
  void rejectsMismatchedKey() {
    assertFalse(ServiceApiKeyValidator.matches(CONFIGURED_KEY, "different-key"));
  }

  @Test
  void checksMinimumConfiguredKeyLength() {
    assertTrue(ServiceApiKeyValidator.isConfigured(CONFIGURED_KEY, 32));
    assertFalse(ServiceApiKeyValidator.isConfigured("short-key", 32));
    assertFalse(ServiceApiKeyValidator.isConfigured("   ", 0));
  }
}
