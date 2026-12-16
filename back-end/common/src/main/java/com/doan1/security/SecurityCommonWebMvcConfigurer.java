package com.doan1.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SecurityCommonWebMvcConfigurer implements WebMvcConfigurer {

  private final RequiresRoleInterceptor requiresRoleInterceptor;

  public SecurityCommonWebMvcConfigurer(RequiresRoleInterceptor requiresRoleInterceptor) {
    this.requiresRoleInterceptor = requiresRoleInterceptor;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(requiresRoleInterceptor);
  }
}
