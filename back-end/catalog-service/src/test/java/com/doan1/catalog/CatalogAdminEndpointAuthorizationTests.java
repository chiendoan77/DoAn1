package com.doan1.catalog;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.doan1.catalog.controller.admin.AdminCategoryController;
import com.doan1.catalog.controller.admin.AdminPackageController;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;

class CatalogAdminEndpointAuthorizationTests {

  @Test
  void adminEndpointsRequireAdminRole() {
    assertAdminEndpointsRequireAdmin(AdminCategoryController.class, AdminPackageController.class);
  }

  private static void assertAdminEndpointsRequireAdmin(Class<?>... controllers) {
    int adminEndpointCount = 0;
    for (Class<?> controller : controllers) {
      for (Method method : controller.getDeclaredMethods()) {
        if (!isAdminEndpoint(controller, method)) {
          continue;
        }
        adminEndpointCount++;
        RequiresRole requiredRole =
            AnnotatedElementUtils.findMergedAnnotation(method, RequiresRole.class);
        if (requiredRole == null) {
          requiredRole = AnnotatedElementUtils.findMergedAnnotation(controller, RequiresRole.class);
        }
        assertNotNull(requiredRole, controller.getSimpleName() + "." + method.getName());
        assertTrue(
            Arrays.asList(requiredRole.value()).contains(Roles.ADMIN),
            controller.getSimpleName() + "." + method.getName());
      }
    }
    assertTrue(adminEndpointCount > 0);
  }

  private static boolean isAdminEndpoint(Class<?> controller, Method method) {
    String[] controllerPaths = paths(controller);
    String[] methodPaths = paths(method);
    return Arrays.stream(controllerPaths)
        .anyMatch(
            controllerPath ->
                Arrays.stream(methodPaths)
                    .map(methodPath -> controllerPath + methodPath)
                    .anyMatch(path -> path.contains("/admin/") || path.endsWith("/admin")));
  }

  private static String[] paths(AnnotatedElement element) {
    RequestMapping mapping =
        AnnotatedElementUtils.findMergedAnnotation(element, RequestMapping.class);
    return mapping == null ? new String[] {""} : mapping.path();
  }
}
