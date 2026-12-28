package com.doan1.api;

/** Absolute counts for the shared Admin work queue. Missing data must never look like zero. */
public record AdminPendingCounts(Long providers, Long categories, Long packages, Long bookings) {
  public AdminPendingCounts {
    if (!valid(providers) || !valid(categories) || !valid(packages) || !valid(bookings)) {
      throw new IllegalArgumentException("Invalid Admin counts");
    }
  }

  private static boolean valid(Long count) {
    return count != null && count >= 0;
  }
}
