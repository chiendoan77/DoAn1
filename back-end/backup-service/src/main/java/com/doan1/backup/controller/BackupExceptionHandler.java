package com.doan1.backup.controller;

import com.doan1.api.ErrorCode;
import com.doan1.api.ProblemDetails;
import com.doan1.api.CodedResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class BackupExceptionHandler {
  private static final Logger LOGGER = LoggerFactory.getLogger(BackupExceptionHandler.class);

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ProblemDetail> responseStatus(ResponseStatusException exception) {
    ErrorCode code =
        CodedResponseStatusException.errorCodeOf(
            exception,
            switch (exception.getStatusCode().value()) {
              case 400 -> ErrorCode.VALIDATION_FAILED;
              case 401 -> ErrorCode.UNAUTHORIZED;
              case 403 -> ErrorCode.FORBIDDEN;
              case 404 -> ErrorCode.NOT_FOUND;
              case 409 -> ErrorCode.CONFLICT;
              default -> ErrorCode.INTERNAL_ERROR;
            });
    return ResponseEntity.status(exception.getStatusCode())
        .body(
            ProblemDetails.of(
                exception.getStatusCode(),
                exception.getReason() == null ? "Yêu cầu không hợp lệ." : exception.getReason(),
                code));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ProblemDetail> invalidRequest(IllegalArgumentException exception) {
    String detail =
        exception.getMessage() == null ? "Yêu cầu không hợp lệ." : exception.getMessage();
    return ResponseEntity.badRequest()
        .body(ProblemDetails.of(HttpStatus.BAD_REQUEST, detail, ErrorCode.VALIDATION_FAILED));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ProblemDetail> failure(Exception exception) {
    LOGGER.error("Backup API request failed", exception);
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(
            ProblemDetails.of(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Không thể hoàn tất thao tác backup lúc này.",
                ErrorCode.UPSTREAM_UNAVAILABLE));
  }
}
