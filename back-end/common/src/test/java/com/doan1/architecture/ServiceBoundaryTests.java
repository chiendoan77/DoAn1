package com.doan1.architecture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

/** Parse sources without loading sibling modules or starting Spring. */
class ServiceBoundaryTests {
  private static final Map<String, String> OWNERS =
      Map.of(
          "api-gateway",
          "gateway",
          "backup-service",
          "backup",
          "booking-service",
          "booking",
          "catalog-service",
          "catalog",
          "identity-service",
          "identity",
          "notification-service",
          "notification",
          "profile-service",
          "profile",
          "review-service",
          "review",
          "common",
          "common");

  @Test
  void productionDependenciesRespectBoundaries() throws Exception {
    Path backend = Path.of(System.getProperty("basedir", ".")).toAbsolutePath().getParent();
    Set<String> violations = new TreeSet<>();
    var compiler = ToolProvider.getSystemJavaCompiler();
    try (var manager = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
      for (var entry : OWNERS.entrySet()) {
        Path sources = backend.resolve(entry.getKey()).resolve("src/main/java");
        try (var paths = Files.walk(sources)) {
          var files = paths.filter(p -> p.toString().endsWith(".java")).toList();
          assertFalse(files.isEmpty(), entry.getKey());
          var task =
              (JavacTask)
                  compiler.getTask(
                      null,
                      manager,
                      null,
                      List.of("-proc:none"),
                      null,
                      manager.getJavaFileObjectsFromPaths(files));
          for (var unit : task.parse()) check(unit, entry.getValue(), violations);
        }
      }
    }
    assertTrue(violations.isEmpty(), () -> String.join("\n", violations));
  }

  @Test
  void rejectsDirectInfrastructureAndSiblingDependencies() {
    assertTrue(
        forbidden(
            "booking",
            "com.doan1.booking.controller.",
            "com.doan1.booking.repository.BookingRepository"));
    assertTrue(
        forbidden("booking", "com.doan1.booking.service.", "org.springframework.http.HttpStatus"));
    assertTrue(
        forbidden(
            "booking", "com.doan1.booking.service.", "com.doan1.booking.client.CatalogClient"));
    assertTrue(
        forbidden("booking", "com.doan1.booking.service.", "com.doan1.catalog.entity.Category"));
    assertFalse(
        forbidden(
            "booking", "com.doan1.booking.service.", "com.doan1.booking.port.BookingCatalog"));
  }

  private static void check(CompilationUnitTree unit, String owner, Set<String> violations) {
    String layer = unit.getPackageName().toString() + ".";
    new TreeScanner<Void, Void>() {
      @Override
      public Void visitMemberSelect(MemberSelectTree tree, Void unused) {
        String ref = tree.toString();
        if (ref.startsWith("com.doan1.")
            || ref.startsWith("org.springframework.")
            || ref.startsWith("jakarta.servlet.")) {
          if (forbidden(owner, layer, ref))
            violations.add(unit.getSourceFile().getName() + " -> " + ref);
          return null;
        }
        return super.visitMemberSelect(tree, unused);
      }
    }.scan(unit, null);
  }

  private static boolean forbidden(String owner, String layer, String ref) {
    if (ref.startsWith("com.doan1.")) {
      String target = ref.split("\\.")[2];
      if (OWNERS.containsValue(target) && !target.equals(owner)) return true;
      if (ref.startsWith("com.doan1.security.test.")) return true;
    }
    if (layer.contains(".controller."))
      return ref.contains(".repository.") || ref.contains(".entity.") || ref.contains(".client.");
    if (layer.contains(".service.") && !owner.equals("backup"))
      return ref.startsWith("org.springframework.web.")
          || ref.startsWith("org.springframework.http.")
          || ref.startsWith("jakarta.servlet.")
          || ref.contains(".controller.")
          || ref.contains(".client.");
    if (layer.contains(".entity.") || layer.contains(".enums.") || layer.contains(".port."))
      return ref.startsWith("org.springframework.")
          || ref.startsWith("jakarta.servlet.")
          || ref.contains(".repository.")
          || ref.contains(".controller.")
          || ref.contains(".client.")
          || ref.contains(".service.");
    return false;
  }
}
