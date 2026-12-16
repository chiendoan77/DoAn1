package com.doan1.security;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
  JwtPrincipalService.class,
  RequiresRoleInterceptor.class,
  SecurityCommonWebMvcConfigurer.class
})
public class SecurityCommonAutoConfiguration {}
