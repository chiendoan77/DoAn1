package com.doan1.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RequiresRoleInterceptor implements HandlerInterceptor {

  private final JwtPrincipalService jwtPrincipalService;

  public RequiresRoleInterceptor(JwtPrincipalService jwtPrincipalService) {
    this.jwtPrincipalService = jwtPrincipalService;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
      throws Exception {
    if (!(handler instanceof HandlerMethod handlerMethod)) {
      return true;
    }

    RequiresRole annotation = handlerMethod.getMethodAnnotation(RequiresRole.class);
    if (annotation == null) {
      annotation = handlerMethod.getBeanType().getAnnotation(RequiresRole.class);
    }

    if (annotation != null) {
      JwtPrincipalService.Principal principal = jwtPrincipalService.authenticate(request);
      boolean matched = false;
      for (String role : annotation.value()) {
        if (role.equals(principal.role())) {
          matched = true;
          break;
        }
      }
      if (!matched) {
        throw new ResponseStatusException(
            HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này.");
      }
    }

    return true;
  }
}
