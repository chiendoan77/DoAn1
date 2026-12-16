package com.doan1.api;

public final class PaginationUtils {
  private PaginationUtils() {}

  public static int safePage(int page) {
    return Math.max(page, 0);
  }

  public static int safeSize(int size) {
    return Math.min(Math.max(size, 1), 100);
  }
}
