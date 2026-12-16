package com.doan1.security;

import com.doan1.api.GlobalCommonExceptionHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
  JwtPrincipalService.class,
  RequiresRoleInterceptor.class,
  SecurityCommonWebMvcConfigurer.class,
  GlobalCommonExceptionHandler.class
})
public class SecurityCommonAutoConfiguration {}
