package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class BackupLogBufferTests {
  @Test
  void keepsOnly500NewestEntriesAndAfterFiltersMonotonically() {
    BackupLogBuffer buffer = new BackupLogBuffer(Clock.systemUTC());
    for (int index = 0; index < 510; index++) {
      buffer.append(BackupLogBuffer.Source.BACKUP, BackupLogBuffer.Level.INFO, "line-" + index);
    }

    List<BackupLogBuffer.Entry> entries = buffer.entriesAfter(0);
    assertEquals(500, entries.size());
    assertEquals("line-10", entries.get(0).message());
    assertEquals(510, buffer.lastSeq());
    assertEquals(entries.get(0).seq(), buffer.bufferStartSeq());
    assertTrue(buffer.entriesAfter(510).isEmpty());
  }

  @Test
  void mergesConsecutiveRepeatsWithoutCreatingNewSequence() {
    BackupLogBuffer buffer = new BackupLogBuffer(Clock.systemUTC());
    buffer.append(BackupLogBuffer.Source.DRILL, BackupLogBuffer.Level.WARN, "Không kết nối");
    buffer.append(BackupLogBuffer.Source.DRILL, BackupLogBuffer.Level.WARN, "Không kết nối");
    buffer.append(BackupLogBuffer.Source.DRILL, BackupLogBuffer.Level.WARN, "Không kết nối");

    List<BackupLogBuffer.Entry> entries = buffer.entriesAfter(0);
    assertEquals(1, entries.size());
    assertEquals(1, entries.get(0).seq());
    assertEquals("Không kết nối (lặp lại x3)", entries.get(0).message());
  }

  @Test
  void sanitizesLinesNewlinesAndSecrets() {
    BackupLogBuffer buffer = new BackupLogBuffer(Clock.systemUTC());
    String secret =
        "password=supersecret token=abc123 secret=hidden\naccess_key=KEY"
            + " r2_restore_access_key_id=fixture-id r2_secret_access_key=fixture-secret";
    buffer.append(BackupLogBuffer.Source.SYSTEM, BackupLogBuffer.Level.FAIL, secret);

    String message = buffer.entriesAfter(0).get(0).message();
    assertFalse(message.contains("supersecret"));
    assertFalse(message.contains("abc123"));
    assertFalse(message.contains("hidden"));
    assertFalse(message.contains("KEY"));
    assertFalse(message.contains("fixture"));
    assertFalse(message.contains("\n"));
  }

  @Test
  void handlesConcurrentWritesWithUniqueMonotonicSequence() throws Exception {
    BackupLogBuffer buffer = new BackupLogBuffer(Clock.systemUTC());
    ExecutorService pool = Executors.newFixedThreadPool(8);
    for (int thread = 0; thread < 8; thread++) {
      final int threadNumber = thread;
      pool.execute(
          () -> {
            for (int index = 0; index < 100; index++) {
              buffer.append(
                  BackupLogBuffer.Source.SYSTEM,
                  BackupLogBuffer.Level.INFO,
                  "thread-" + threadNumber + "-" + index);
            }
          });
    }
    pool.shutdown();
    assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

    List<BackupLogBuffer.Entry> entries = buffer.entriesAfter(300);
    assertEquals(500, entries.size());
    for (int index = 1; index < entries.size(); index++) {
      assertTrue(entries.get(index).seq() > entries.get(index - 1).seq());
    }
  }
}
