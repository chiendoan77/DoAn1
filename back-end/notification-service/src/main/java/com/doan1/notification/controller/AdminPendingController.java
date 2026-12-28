package com.doan1.notification.controller;

import com.doan1.api.AdminPendingCounts;
import com.doan1.notification.port.AdminPendingSource;
import com.doan1.notification.service.NotificationService;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;

@RestController
@RequiresRole(Roles.ADMIN)
public class AdminPendingController {
  private final NotificationService notifications;
  private final AdminPendingSource source;
  private final JwtPrincipalService principals;
  private final ObjectMapper json;
  private final Clock clock;

  public AdminPendingController(
      NotificationService notifications,
      AdminPendingSource source,
      JwtPrincipalService principals,
      ObjectMapper json,
      Clock clock) {
    this.notifications = notifications;
    this.source = source;
    this.principals = principals;
    this.json = json;
    this.clock = clock;
  }

  @GetMapping(
      value = "/internal/admin/pending-counts",
      produces = MediaType.APPLICATION_NDJSON_VALUE)
  public ResponseBodyEmitter stream(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer) {
    var expiry = principals.authenticateBearer(bearer).expiresAt();
    if (expiry == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    var output = new ResponseBodyEmitter(0L);
    Thread worker =
        Thread.ofVirtual().name("admin-counts").unstarted(() -> publish(output, bearer, expiry));
    output.onCompletion(worker::interrupt);
    output.onError(error -> worker.interrupt());
    worker.start();
    return output;
  }

  private void publish(ResponseBodyEmitter output, String bearer, Instant expiry) {
    // Subscribe before reading. A burst during a read needs just one more fresh snapshot.
    var dirty = new ArrayBlockingQueue<Boolean>(1);
    Runnable unsubscribe = notifications.subscribeAdminWork(() -> dirty.offer(true));
    dirty.offer(true);
    AdminPendingCounts previous = null;
    try {
      while (clock.instant().isBefore(expiry)) {
        if (dirty.poll(20, TimeUnit.SECONDS) == null) {
          output.send("\n", MediaType.TEXT_PLAIN);
          continue;
        }
        var counts = source.snapshot(bearer);
        if (!clock.instant().isBefore(expiry)) break;
        if (!counts.equals(previous)) {
          output.send(json.writeValueAsString(counts) + "\n", MediaType.TEXT_PLAIN);
          previous = counts;
        }
      }
    } catch (InterruptedException disconnected) {
      Thread.currentThread().interrupt();
    } catch (IOException | RuntimeException unavailable) {
      // Closing the feed tells Backup to mark the counts stale and reconnect.
    } finally {
      unsubscribe.run();
      output.complete();
    }
  }
}
