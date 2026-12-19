package com.doan1.review;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.doan1.review.controller.ReviewController;
import com.doan1.review.service.ReviewService;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import com.doan1.security.test.JwtTestKeys;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@WebMvcTest(ReviewController.class)
class ReviewAdminEndpointAuthorizationTests {
  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  private RequestMappingHandlerMapping handlerMapping;

  @MockitoBean private ReviewService reviewService;
  @MockitoBean private JwtPrincipalService jwtPrincipalService;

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
