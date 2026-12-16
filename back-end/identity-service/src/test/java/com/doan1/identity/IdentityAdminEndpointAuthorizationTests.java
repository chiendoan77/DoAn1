package com.doan1.identity;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.doan1.identity.controller.AccountAdminController;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;

class IdentityAdminEndpointAuthorizationTests {

  @Test
  void adminEndpointsRequireAdminRole() {
    int adminEndpointCount = 0;
    for (Method method : AccountAdminController.class.getDeclaredMethods()) {
      if (!isAdminEndpoint(AccountAdminController.class, method)) {
        continue;
      }
      adminEndpointCount++;
      RequiresRole requiredRole =
          AnnotatedElementUtils.findMergedAnnotation(method, RequiresRole.class);
      if (requiredRole == null) {
        requiredRole =
            AnnotatedElementUtils.findMergedAnnotation(
                AccountAdminController.class, RequiresRole.class);
      }
      assertNotNull(
          requiredRole, AccountAdminController.class.getSimpleName() + "." + method.getName());
      assertTrue(
          Arrays.asList(requiredRole.value()).contains(Roles.ADMIN),
          AccountAdminController.class.getSimpleName() + "." + method.getName());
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
