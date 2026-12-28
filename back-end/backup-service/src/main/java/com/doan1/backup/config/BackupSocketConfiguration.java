package com.doan1.backup.config;

import com.doan1.backup.controller.BackupSocketHandler;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.Roles;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;

@Configuration
@EnableWebSocket
public class BackupSocketConfiguration implements WebSocketConfigurer, HandshakeInterceptor {
  private static final String PATH = "/api/admin/backups/ws";
  private final BackupSocketHandler handler;
  private final JwtPrincipalService principals;
  private final String[] origins;

  public BackupSocketConfiguration(
      BackupSocketHandler handler,
      JwtPrincipalService principals,
      @Value("${backup.websocket.origins:https://localhost,http://localhost:3000}")
          String[] origins) {
    this.handler = handler;
    this.principals = principals;
    this.origins = origins;
  }

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(handler, PATH).addInterceptors(this).setAllowedOrigins(origins);
  }

  @Override
  public boolean beforeHandshake(
      ServerHttpRequest request,
      ServerHttpResponse response,
      WebSocketHandler handler,
      Map<String, Object> attributes) {
    if (!PATH.equals(request.getURI().getRawPath()) || request.getURI().getRawQuery() != null) {
      response.setStatusCode(HttpStatus.BAD_REQUEST);
      return false;
    }
    String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
    if (header == null
        && request.getHeaders().getOrigin() != null
        && request instanceof ServletServerHttpRequest servlet) {
      var cookies = servlet.getServletRequest().getCookies();
      if (cookies != null) {
        for (var cookie : cookies) {
          if ("nhatot_session".equals(cookie.getName())) {
            header = "Bearer " + cookie.getValue();
            break;
          }
        }
      }
    }
    try {
      var token = principals.authenticateBearer(header);
      if (token.expiresAt() == null) {
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
      }
      if (!Roles.ADMIN.equals(token.principal().role())) {
        response.setStatusCode(HttpStatus.FORBIDDEN);
        return false;
      }
      attributes.put("expiresAt", token.expiresAt());
      attributes.put("adminAuthorization", header);
      return true;
    } catch (ResponseStatusException denied) {
      response.setStatusCode(denied.getStatusCode());
      return false;
    }
  }

  @Override
  public void afterHandshake(
      ServerHttpRequest request,
      ServerHttpResponse response,
      WebSocketHandler handler,
      Exception exception) {}
}
