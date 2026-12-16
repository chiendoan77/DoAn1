package com.doan1.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalCommonExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalCommonExceptionHandler.class);

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ProblemDetail handleValidation(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Vui lòng kiểm tra lại thông tin đã nhập.");
    problem.setProperty("code", ErrorCode.VALIDATION_FAILED.name());
    Map<String, String> errors =
        ex.getBindingResult().getFieldErrors().stream()
            .collect(
                Collectors.toMap(
                    err -> err.getField(),
                    err ->
                        err.getDefaultMessage() != null ? err.getDefaultMessage() : "Invalid value",
                    (existing, replacement) -> existing));
    problem.setProperty("errors", errors);
    return problem;
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ProblemDetail handleResponseStatus(
      ResponseStatusException ex, HttpServletRequest request) {
    HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            status, ex.getReason() != null ? ex.getReason() : status.getReasonPhrase());
    ErrorCode code = mapStatusToCode(status);
    problem.setProperty("code", code.name());
    return problem;
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ProblemDetail handleNoResourceFound(
      NoResourceFoundException ex, HttpServletRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Không tìm thấy tài nguyên.");
    problem.setProperty("code", ErrorCode.NOT_FOUND.name());
    return problem;
  }

  @ExceptionHandler(Exception.class)
  public ProblemDetail handleGeneric(Exception ex, HttpServletRequest request) {
    log.error("Unhandled exception processing request: {}", request.getRequestURI(), ex);
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR, "Đã xảy ra lỗi nội bộ hệ thống.");
    problem.setProperty("code", ErrorCode.INTERNAL_ERROR.name());
    return problem;
  }

  private ErrorCode mapStatusToCode(HttpStatus status) {
    return switch (status) {
      case BAD_REQUEST -> ErrorCode.VALIDATION_FAILED;
      case UNAUTHORIZED -> ErrorCode.UNAUTHORIZED;
      case FORBIDDEN -> ErrorCode.FORBIDDEN;
      case NOT_FOUND -> ErrorCode.NOT_FOUND;
      case CONFLICT -> ErrorCode.CONFLICT;
      case TOO_MANY_REQUESTS -> ErrorCode.RATE_LIMITED;
      case SERVICE_UNAVAILABLE, GATEWAY_TIMEOUT -> ErrorCode.UPSTREAM_UNAVAILABLE;
      default -> ErrorCode.INTERNAL_ERROR;
    };
  }
}
