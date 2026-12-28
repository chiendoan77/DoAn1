package com.doan1.backup.controller;

import com.doan1.backup.service.AdminPendingFeed;
import com.doan1.backup.service.BackupLogBuffer;
import com.doan1.backup.service.BackupService;
import com.doan1.backup.service.BackupStateStore;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class BackupSocketHandler extends TextWebSocketHandler {
  private static final long HEARTBEAT_MS = 25_000;
  private static final TextMessage HEARTBEAT = new TextMessage("{\"type\":\"heartbeat\"}");
  private final Map<String, Client> clients = new ConcurrentHashMap<>();
  private final BackupService backups;
  private final AdminPendingFeed pending;
  private final BackupStateStore state;
  private final BackupLogBuffer logs;
  private final ObjectMapper json;
  private final Clock clock;

  public BackupSocketHandler(
      BackupService backups,
      AdminPendingFeed pending,
      BackupStateStore state,
      BackupLogBuffer logs,
      ObjectMapper json,
      Clock clock) {
    this.backups = backups;
    this.pending = pending;
    this.state = state;
    this.logs = logs;
    this.json = json;
    this.clock = clock;
    logs.onEntry(entry -> publish(Map.of("type", "log", "entry", entry)));
    backups.onStatus(status -> publish(Map.of("type", "status", "status", status)));
  }

  @Override
  public void afterConnectionEstablished(WebSocketSession session) throws IOException {
    session.setTextMessageSizeLimit(1024);
    var client = new Client(session);
    // Register under both producer locks. No write can slip between snapshot and subscription.
    synchronized (state) {
      synchronized (logs) {
        client.offer(
            message(
                Map.of(
                    "type",
                    "snapshot",
                    "status",
                    backups.status(),
                    "entries",
                    logs.entriesAfter(0),
                    "lastSeq",
                    logs.lastSeq())));
        clients.put(session.getId(), client);
      }
    }
    client.writer.start();
  }

  @Override
  protected void handleTextMessage(WebSocketSession session, TextMessage message)
      throws IOException {
    var client = clients.get(session.getId());
    if (client == null) return;
    try {
      var request = json.readTree(message.getPayload());
      var cursor = request.path("lastSeq");
      if (!"resume".equals(request.path("type").asText())
          || !cursor.isIntegralNumber()
          || !cursor.canConvertToLong()
          || cursor.longValue() < 0) {
        session.close(CloseStatus.BAD_DATA);
        return;
      }
      long after = cursor.longValue();
      synchronized (logs) {
        if (after > logs.lastSeq()
            || (after < logs.bufferStartSeq() && (after != 0 || logs.bufferStartSeq() > 1))) {
          client.offer(message(Map.of("type", "reset")));
        } else {
          client.offer(
              message(
                  Map.of(
                      "type",
                      "resume",
                      "entries",
                      logs.entriesAfter(after),
                      "lastSeq",
                      logs.lastSeq())));
        }
      }
    } catch (JsonProcessingException invalid) {
      session.close(CloseStatus.BAD_DATA);
    }
  }

  private TextMessage message(Map<String, ?> event) throws JsonProcessingException {
    return new TextMessage(json.writeValueAsString(event));
  }

  private void publish(Map<String, ?> event) {
    if (clients.isEmpty()) return;
    try {
      var frame = message(event);
      clients.values().forEach(client -> client.offer(frame));
    } catch (JsonProcessingException | RuntimeException failure) {
      // A missed change requires a fresh snapshot. Never fail a backup because of a client.
      clients.values().forEach(client -> client.writer.interrupt());
    }
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    var client = clients.remove(session.getId());
    if (client != null) client.writer.interrupt();
  }

  // One bounded queue per session keeps slow peers and socket I/O off the worker threads.
  private final class Client implements Runnable {
    private final WebSocketSession session;
    private final ArrayBlockingQueue<TextMessage> queue = new ArrayBlockingQueue<>(128);
    private final Thread writer = Thread.ofVirtual().name("backup-websocket").unstarted(this);

    Client(WebSocketSession session) {
      this.session = session;
    }

    void offer(TextMessage frame) {
      if (!queue.offer(frame)) writer.interrupt();
    }

    @Override
    public void run() {
      CloseStatus reason = CloseStatus.SERVER_ERROR;
      String bearer = (String) session.getAttributes().remove("adminAuthorization");
      Thread reader =
          Thread.ofVirtual()
              .name("admin-pending")
              .start(
                  () ->
                      pending.listen(
                          bearer,
                          counts -> {
                            try {
                              offer(message(Map.of("type", "adminCounts", "counts", counts)));
                            } catch (JsonProcessingException failure) {
                              writer.interrupt();
                            }
                          },
                          () -> offer(new TextMessage("{\"type\":\"adminCountsUnavailable\"}"))));
      try {
        var expires = (Instant) session.getAttributes().get("expiresAt");
        var heartbeat = clock.instant().plusMillis(HEARTBEAT_MS);
        while (session.isOpen()) {
          var now = clock.instant();
          if (!now.isBefore(expires)) {
            reason = CloseStatus.POLICY_VIOLATION;
            break;
          }
          if (!now.isBefore(heartbeat)) {
            session.sendMessage(HEARTBEAT);
            heartbeat = now.plusMillis(HEARTBEAT_MS);
            continue;
          }
          var deadline = heartbeat.isBefore(expires) ? heartbeat : expires;
          var frame = queue.poll(Duration.between(now, deadline).toNanos(), TimeUnit.NANOSECONDS);
          if (frame != null && clock.instant().isBefore(expires)) session.sendMessage(frame);
        }
      } catch (InterruptedException | IOException failure) {
        // Disconnected, too slow, or unable to send. Reconnect starts with a new snapshot.
      } finally {
        reader.interrupt();
        clients.remove(session.getId(), this);
        try {
          if (session.isOpen()) session.close(reason);
        } catch (IOException ignored) {
          // Transport has already closed.
        }
      }
    }
  }
}
