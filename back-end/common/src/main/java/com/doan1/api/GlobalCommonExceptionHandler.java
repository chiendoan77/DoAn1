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
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalCommonExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalCommonExceptionHandler.class);

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<Object> handleUnreadableBody(
      HttpMessageNotReadableException ex, WebRequest request) {
    return ResponseEntity.badRequest()
        .body(
            ProblemDetails.of(
                HttpStatus.BAD_REQUEST,
                "Nội dung JSON không hợp lệ.",
                ErrorCode.VALIDATION_FAILED));
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<Object> handleMethodNotAllowed(
      HttpRequestMethodNotSupportedException ex, WebRequest request) {
    HttpStatus status = HttpStatus.METHOD_NOT_ALLOWED;
    return ResponseEntity.status(status)
        .header("Allow", ex.getMethod().toString())
        .body(
            ProblemDetails.of(
                status,
                "Phương thức HTTP không được hỗ trợ cho endpoint này.",
                ErrorCode.VALIDATION_FAILED));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<Object> handleUploadTooLarge(
      MaxUploadSizeExceededException ex, WebRequest request) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(
            ProblemDetails.of(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "Dung lượng tệp tải lên vượt quá giới hạn.",
                ErrorCode.VALIDATION_FAILED));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Object> handleValidation(
      MethodArgumentNotValidException ex, WebRequest request) {
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.BAD_REQUEST,
            "Vui lòng kiểm tra lại thông tin đã nhập.",
            ErrorCode.VALIDATION_FAILED);
    Map<String, String> errors =
        ex.getBindingResult().getFieldErrors().stream()
            .collect(
                Collectors.toMap(
                    err -> err.getField(),
                    err ->
                        err.getDefaultMessage() != null ? err.getDefaultMessage() : "Invalid value",
                    (existing, replacement) -> existing));
    problem.setProperty("errors", errors);
    return ResponseEntity.badRequest().body(problem);
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Object> handleResponseStatus(
      ResponseStatusException ex, HttpServletRequest request) {
    HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            status, ex.getReason() != null ? ex.getReason() : status.getReasonPhrase());
    ErrorCode code = mapStatusToCode(status);
    problem.setProperty("code", code.name());
    return ResponseEntity.status(status).body(problem);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<Object> handleNoResourceFound(
      NoResourceFoundException ex, HttpServletRequest request) {
    ProblemDetail problem =
        ProblemDetails.of(HttpStatus.NOT_FOUND, "Không tìm thấy tài nguyên.", ErrorCode.NOT_FOUND);
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Object> handleGeneric(Exception ex, HttpServletRequest request) {
    log.error("Unhandled exception processing request: {}", request.getRequestURI(), ex);
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "Đã xảy ra lỗi nội bộ hệ thống.",
            ErrorCode.INTERNAL_ERROR);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problem);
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
