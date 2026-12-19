package com.doan1.identity;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import com.doan1.security.test.JwtTestKeys;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(
    classes = IdentityServiceApplication.class,
    properties = {
      "spring.datasource.url=jdbc:h2:mem:identity-admin-auth;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.flyway.enabled=false",
      "spring.jpa.hibernate.ddl-auto=create-drop"
    })
class IdentityAdminEndpointAuthorizationTests {
  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  private RequestMappingHandlerMapping handlerMapping;

  @DynamicPropertySource
  static void keys(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerKeyPair(registry);
  }

  private int checked;

  @BeforeEach
  void resetCount() {
    checked = 0;
  }

  @Test
  void registeredAdminEndpointsRequireAdminRole() {
    handlerMapping
        .getHandlerMethods()
        .forEach(
            (mapping, handler) ->
                mapping
                    .getPathPatternsCondition()
                    .getPatterns()
                    .forEach(
                        pattern -> {
                          String path = pattern.getPatternString();
                          if (path.contains("/admin/")) {
                            assertHandlerRole(handler, Roles.ADMIN, path);
                          } else if (path.contains("/provider/")) {
                            assertHandlerRole(handler, Roles.PROVIDER, path);
                          } else if (path.contains("/customer/")) {
                            assertHandlerRole(handler, Roles.CUSTOMER, path);
                          }
                        }));
    assertTrue(checked > 0);
  }

  private void assertHandlerRole(HandlerMethod handler, String role, String path) {
    checked++;
    RequiresRole methodRole = handler.getMethod().getAnnotation(RequiresRole.class);
    if (methodRole == null) {
      methodRole = handler.getBeanType().getAnnotation(RequiresRole.class);
    }
    assertTrue(
        methodRole != null && Arrays.asList(methodRole.value()).contains(role),
        "Handler " + handler + " at " + path + " lacks " + role);
  }
}
