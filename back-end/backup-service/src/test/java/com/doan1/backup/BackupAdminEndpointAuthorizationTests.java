package com.doan1.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import com.doan1.security.test.JwtTestKeys;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@AutoConfigureObservability(tracing = false)
@AutoConfigureMockMvc
@SpringBootTest(
    classes = BackupServiceApplication.class,
    properties = {
      "spring.datasource.url=jdbc:h2:mem:backup-admin-auth;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.flyway.enabled=false",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "backup.state-dir=target/backup-test-state",
      "backup.schedule.full-backup-seconds=601",
      "backup.schedule.binlog-archive-seconds=59"
    })
class BackupAdminEndpointAuthorizationTests {
  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  private RequestMappingHandlerMapping handlerMapping;

  // Register the real tasks without starting MySQL processes from a Spring context test.
  @MockitoBean private TaskScheduler scheduler;
  @Autowired private ScheduledTaskHolder scheduledTasks;

  @Test
  void internalScrapeDoesNotRequireAdminJwtButAdminStatusDoes(@Autowired MockMvc mvc)
      throws Exception {
    var scrape = mvc.perform(get("/actuator/prometheus")).andReturn().getResponse();
    assertEquals(200, scrape.getStatus());
    String text = scrape.getContentAsString();
    for (String metric :
        java.util.List.of(
            "backup_state_available",
            "backup_temp_free_bytes",
            "backup_binlog_missing_ranges",
            "backup_operation_running_seconds",
            "backup_full_age_seconds",
            "backup_error_active",
            "backup_drill_last_success_timestamp_seconds")) {
      assertTrue(text.contains(metric), metric);
    }
    var admin = mvc.perform(get("/api/admin/backups/status")).andReturn().getResponse();
    assertTrue(admin.getStatus() == 401 || admin.getStatus() == 403);
  }

  @Test
  void normalApplicationStillSchedulesBothBackupJobs() {
    var delays =
        scheduledTasks.getScheduledTasks().stream()
            .map(task -> task.getTask())
            .filter(FixedDelayTask.class::isInstance)
            .map(task -> ((FixedDelayTask) task).getIntervalDuration())
            .toList();
    assertTrue(delays.contains(Duration.ofSeconds(601)));
    assertTrue(delays.contains(Duration.ofSeconds(59)));
  }

  @DynamicPropertySource
  static void keys(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
  }

  @Test
  void registeredRoleEndpointsRequireMatchingRole() {
    int checked = 0;
    for (var entry : handlerMapping.getHandlerMethods().entrySet()) {
      HandlerMethod handler = entry.getValue();
      for (var pattern : entry.getKey().getPathPatternsCondition().getPatterns()) {
        String path = pattern.getPatternString();
        String role =
            path.contains("/admin/")
                ? Roles.ADMIN
                : path.contains("/provider/")
                    ? Roles.PROVIDER
                    : path.contains("/customer/") ? Roles.CUSTOMER : null;
        if (role == null) continue;
        checked++;
        RequiresRole required = handler.getMethod().getAnnotation(RequiresRole.class);
        if (required == null) required = handler.getBeanType().getAnnotation(RequiresRole.class);
        assertTrue(
            required != null && Arrays.asList(required.value()).contains(role),
            "Handler " + handler + " at " + path + " lacks " + role);
      }
    }
    assertTrue(checked > 0);
  }
}
