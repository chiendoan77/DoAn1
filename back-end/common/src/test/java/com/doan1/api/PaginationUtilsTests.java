package com.doan1.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PaginationUtilsTests {

  @Test
  void testSafePage() {
    assertEquals(0, PaginationUtils.safePage(-5));
    assertEquals(0, PaginationUtils.safePage(0));
    assertEquals(3, PaginationUtils.safePage(3));
  }

  @Test
  void testSafeSize() {
    assertEquals(1, PaginationUtils.safeSize(0));
    assertEquals(1, PaginationUtils.safeSize(-10));
    assertEquals(20, PaginationUtils.safeSize(20));
    assertEquals(100, PaginationUtils.safeSize(1000));
  }
}
