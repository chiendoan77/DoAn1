package com.doan1.backup;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.doan1.api.AdminPendingCounts;
import com.doan1.backup.service.AdminPendingFeed;
import com.doan1.backup.service.BackupLogBuffer;
import com.doan1.backup.service.BackupScheduler;
import com.doan1.backup.service.BackupStateStore;
import com.doan1.security.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BackupSocketTests implements WebSocket.Listener {
  @TempDir static Path directory;
  @MockitoBean BackupScheduler scheduler;
  @MockitoBean AdminPendingFeed pending;
  @LocalServerPort int port;
  @Autowired ObjectMapper json;
  @Autowired BackupStateStore state;
  @Autowired BackupLogBuffer logs;
  private final LinkedBlockingQueue<String> frames = new LinkedBlockingQueue<>();
  private final StringBuilder text = new StringBuilder();

  @DynamicPropertySource
  static void configure(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
    registry.add("backup.state-dir", directory::toString);
  }

  @Override
  public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
    text.append(data);
    if (last) {
      frames.add(text.toString());
      text.setLength(0);
    }
    socket.request(1);
    return null;
  }

  private WebSocket connect(String role, boolean cookie, String origin) {
    var token = JwtTestKeys.token(UUID.randomUUID(), role, "Test");
    var builder = HttpClient.newHttpClient().newWebSocketBuilder();
    if (cookie) builder.header("Cookie", "nhatot_session=" + token);
    else builder.header("Authorization", "Bearer " + token);
    if (origin != null) builder.header("Origin", origin);
    return builder
        .buildAsync(URI.create("ws://localhost:" + port + "/api/admin/backups/ws"), this)
        .join();
  }

  private JsonNode next(String type) throws Exception {
    String frame = frames.poll(5, TimeUnit.SECONDS);
    assertNotNull(frame, type);
    var node = json.readTree(frame);
    assertEquals(type, node.path("type").asText());
    return node;
  }

  @Test
  void deniesNonAdminAndUntrustedCookieOrigins() {
    var denied = assertThrows(CompletionException.class, () -> connect("CUSTOMER", false, null));
    assertEquals(
        403,
        assertInstanceOf(WebSocketHandshakeException.class, denied.getCause())
            .getResponse()
            .statusCode());
    var crossSite =
        assertThrows(
            CompletionException.class, () -> connect("ADMIN", true, "https://elsewhere.invalid"));
    assertEquals(
        403,
        assertInstanceOf(WebSocketHandshakeException.class, crossSite.getCause())
            .getResponse()
            .statusCode());
  }

  @Test
  void snapshotThenOrderedChangesAndResumeWithoutDuplicates() throws Exception {
    state.updateStatus(Map.of("operationId", "a", "operationStatus", "RUNNING"));
    logs.append(BackupLogBuffer.Source.SYSTEM, BackupLogBuffer.Level.INFO, "before");
    long cursor = logs.lastSeq();
    var socket = connect("ADMIN", true, "https://localhost");
    try {
      var first = next("snapshot");
      assertEquals(cursor, first.path("lastSeq").asLong());
      assertEquals(
          cursor, first.path("entries").get(first.path("entries").size() - 1).path("seq").asLong());
      assertEquals("RUNNING", first.at("/status/operationStatus").asText());
      logs.append(BackupLogBuffer.Source.BACKUP, BackupLogBuffer.Level.OK, "after token=secret");
      state.updateStatus(Map.of("operationStatus", "FAILED", "operationError", "private detail"));
      var entry = next("log").path("entry");
      assertEquals(cursor + 1, entry.path("seq").asLong());
      assertEquals("after token=***", entry.path("message").asText());
      var status = next("status").path("status");
      assertEquals("FAILED", status.path("operationStatus").asText());
      assertFalse(status.toString().contains("private detail"));
      assertTrue(status.has("r2Warnings"));
      socket.sendText("{\"type\":\"resume\",\"lastSeq\":" + cursor + "}", true).join();
      var replay = next("resume").path("entries");
      assertEquals(1, replay.size());
      assertEquals(entry, replay.get(0));
      socket.sendText("{\"type\":\"resume\",\"lastSeq\":" + (cursor + 1) + "}", true).join();
      assertEquals(0, next("resume").path("entries").size());
      logs.append(BackupLogBuffer.Source.BACKUP, BackupLogBuffer.Level.OK, "after token=secret");
      var repeated = next("log").path("entry");
      assertEquals(cursor + 1, repeated.path("seq").asLong());
      assertTrue(repeated.path("message").asText().contains("x2"));
    } finally {
      socket.sendClose(1000, "done").join();
    }
  }

  @Test
  void relaysCountsOnlyAfterSnapshotAndKeepsLogsWhenNotificationDisconnects() throws Exception {
    doAnswer(
            invocation -> {
              java.util.function.Consumer<AdminPendingCounts> send = invocation.getArgument(1);
              Runnable unavailable = invocation.getArgument(2);
              send.accept(new AdminPendingCounts(1L, 2L, 3L, 4L));
              unavailable.run();
              send.accept(new AdminPendingCounts(1L, 2L, 3L, 0L));
              return null;
            })
        .when(pending)
        .listen(startsWith("Bearer "), any(), any());
    var socket = connect("ADMIN", true, "https://localhost");
    try {
      next("snapshot");
      var counts = next("adminCounts");
      assertEquals(4, counts.at("/counts/bookings").intValue());
      assertFalse(counts.toString().contains("Bearer"));
      next("adminCountsUnavailable");
      assertEquals(0, next("adminCounts").at("/counts/bookings").intValue());
      logs.append(BackupLogBuffer.Source.SYSTEM, BackupLogBuffer.Level.INFO, "still live");
      assertEquals("still live", next("log").at("/entry/message").asText());
    } finally {
      socket.sendClose(1000, "done").join();
    }
  }

  @Test
  void sendsOnlyLast500AndResetsExpiredCursor() throws Exception {
    for (int i = 0; i < 501; i++)
      logs.append(BackupLogBuffer.Source.SYSTEM, BackupLogBuffer.Level.INFO, "line " + i);
    var socket = connect("ADMIN", false, null);
    try {
      var entries = next("snapshot").path("entries");
      assertEquals(500, entries.size());
      assertEquals("line 1", entries.get(0).path("message").asText());
      socket.sendText("{\"type\":\"resume\",\"lastSeq\":1}", true).join();
      next("reset");
    } finally {
      socket.sendClose(1000, "done").join();
    }
  }
}
