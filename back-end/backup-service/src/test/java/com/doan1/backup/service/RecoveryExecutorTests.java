package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RecoveryExecutorTests {
  @TempDir Path dir;
  private final ByteArrayOutputStream sent = new ByteArrayOutputStream();
  private final ProcessBuilder command = mock(ProcessBuilder.class);
  private final RecoveryPlanner.Plan plan = mock(RecoveryPlanner.Plan.class);
  private Path marker;
  private RecoveryAudit audit;
  private Path dump;

  @BeforeEach
  void setup() throws Exception {
    marker = dir.resolve("attempt.log");
    audit = new RecoveryAudit(marker);
    dump = Files.writeString(dir.resolve("full.sql"), "CREATE DATABASE doan1_review;");
    var child = mock(Process.class);
    when(command.start()).thenReturn(child);
    when(child.getOutputStream()).thenReturn(sent);
    when(child.inputReader(StandardCharsets.UTF_8))
        .thenReturn(new BufferedReader(new StringReader("identity\n0\tuuid\n")));
    when(plan.targetUuid()).thenReturn("uuid");
    when(plan.planId()).thenReturn("plan");
    when(plan.backupId()).thenReturn("backup");
    when(plan.tables()).thenReturn(List.of("doan1_review.reviews"));
  }

  @Test
  void refuseAnOpenTransactionBeforeReadingBackRows() {
    assertTrue(
        RecoveryExecutor.verificationSql().stripLeading().startsWith("SET TRANSACTION READ ONLY;"));
  }

  @Test
  void refusesChangedConnectionWithoutSendingDumpOrCreatingMarker() {
    assertThrows(
        IllegalStateException.class,
        () ->
            MysqlClient.importPrepared(
                command,
                "probe",
                line -> {
                  assertEquals("identity", line);
                  throw new IllegalStateException("wrong server");
                },
                dump,
                plan,
                audit));
    assertEquals("probe;\n", sent.toString(StandardCharsets.UTF_8));
    assertFalse(Files.exists(marker));
  }

  @Test
  void lockLoserDoesNotOwnTheWinnersIncompleteMarker() throws Exception {
    var winner = new RecoveryAudit(marker);
    winner.begin(plan);
    var failure =
        assertThrows(
            IllegalStateException.class,
            () ->
                MysqlClient.importPrepared(
                    command,
                    "probe",
                    line -> {
                      throw new IllegalStateException("Recovery lock unavailable.");
                    },
                    dump,
                    plan,
                    audit));
    assertEquals("Recovery lock unavailable.", failure.getMessage());
    assertFalse(audit.incomplete());
    assertTrue(winner.incomplete());
    assertEquals("probe;\n", sent.toString(StandardCharsets.UTF_8));
    assertEquals("INCOMPLETE backup plan\n", Files.readString(marker));
    winner.verified(plan);
    assertFalse(winner.incomplete());
    assertEquals(
        "INCOMPLETE backup plan\nSTRUCTURE_VERIFIED backup plan\n", Files.readString(marker));
  }

  @Test
  void keepsEvidenceIfSessionLosesLockAndRefusesRetryEvenWhenTargetIsEmpty() throws Exception {
    var error =
        assertThrows(
            IllegalStateException.class,
            () ->
                MysqlClient.importPrepared(
                    command, "probe", line -> assertEquals("identity", line), dump, plan, audit));
    assertTrue(audit.incomplete());
    assertEquals("LOCK_OR_TARGET_CHANGED", error.getMessage());
    assertTrue(
        sent.toString(StandardCharsets.UTF_8)
            .endsWith("SELECT RELEASE_LOCK('doan1_recovery'),@@server_uuid;\n"));
    assertTrue(sent.toString(StandardCharsets.UTF_8).contains("CREATE DATABASE"));
    assertEquals("INCOMPLETE backup plan\n", Files.readString(marker));
    sent.reset();
    setup();
    assertThrows(
        FileAlreadyExistsException.class,
        () ->
            MysqlClient.importPrepared(
                command, "probe", line -> assertEquals("identity", line), dump, plan, audit));
    assertFalse(audit.incomplete());
    assertEquals("probe;\n", sent.toString(StandardCharsets.UTF_8));
    assertEquals("INCOMPLETE backup plan\n", Files.readString(marker));
  }
}
