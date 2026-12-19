package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class BackupServiceTests {
  @Test
  void decodesMysqlCapturedOutputContainingBinaryBytes() {
    byte[] output = new byte[] {'a', 'b', (byte) 0xff, 'c'};
    String decoded = MysqlClient.decodeCapturedOutput(output);
    assertEquals("ab\ufffdc", decoded);
  }

  @Test
  void extractsCurrentMysqlBinlogPosition() {
    byte[] header =
        ("-- CHANGE REPLICATION SOURCE TO "
                + "SOURCE_LOG_FILE='doan1-bin.000017', SOURCE_LOG_POS=982;\n")
            .getBytes(StandardCharsets.UTF_8);

    assertEquals(
        new BackupService.BinlogStart("doan1-bin.000017", 982),
        BackupService.extractBinlogStart(header));
  }

  @Test
  void extractsLegacyMysqlBinlogPosition() {
    byte[] header =
        "-- CHANGE MASTER TO MASTER_LOG_FILE='doan1-bin.000003', MASTER_LOG_POS=4;\n"
            .getBytes(StandardCharsets.UTF_8);

    assertEquals(
        new BackupService.BinlogStart("doan1-bin.000003", 4),
        BackupService.extractBinlogStart(header));
  }

  @Test
  void rejectsDumpWithoutBinlogPosition() {
    assertNull(
        BackupService.extractBinlogStart(
            "CREATE DATABASE doan1_identity;\n".getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  void reportsGapsInSortedBinlogSequences() {
    assertEquals(
        List.of("19..19"),
        BackupService.missingBinlogRanges(
            List.of("doan1-bin.000020", "doan1-bin.000017", "doan1-bin.000018")));
  }

  @Test
  void ignoresMalformedBinlogNamesWhenCheckingGaps() {
    assertEquals(
        List.of(),
        BackupService.missingBinlogRanges(
            List.of("doan1-bin.index", "unrelated", "doan1-bin.000001", "doan1-bin.000002")));
  }
}
