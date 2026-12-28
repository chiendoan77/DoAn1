package com.doan1.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalCommonExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalCommonExceptionHandler.class);

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    return ResponseEntity.badRequest()
        .body(
            ProblemDetails.of(
                HttpStatus.BAD_REQUEST,
                "Nội dung JSON không hợp lệ.",
                ErrorCode.VALIDATION_FAILED));
  }

  @Override
  protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
      HttpRequestMethodNotSupportedException ex,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    HttpStatus status = HttpStatus.METHOD_NOT_ALLOWED;
    String allow =
        ex.getSupportedHttpMethods() == null
            ? ""
            : ex.getSupportedHttpMethods().stream()
                .map(Object::toString)
                .collect(Collectors.joining(", "));
    return ResponseEntity.status(status)
        .header("Allow", allow)
        .body(
            ProblemDetails.of(
                status,
                "Phương thức HTTP không được hỗ trợ cho endpoint này.",
                ErrorCode.METHOD_NOT_ALLOWED));
  }

  @Override
  protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
      MaxUploadSizeExceededException ex,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(
            ProblemDetails.of(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "Dung lượng tệp tải lên vượt quá giới hạn.",
                ErrorCode.PAYLOAD_TOO_LARGE));
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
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

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    HttpStatus status = HttpStatus.valueOf(statusCode.value());
    String detail =
        switch (status) {
          case BAD_REQUEST -> "Yêu cầu không hợp lệ.";
          case UNAUTHORIZED -> "Vui lòng đăng nhập để tiếp tục.";
          case FORBIDDEN -> "Bạn không có quyền thực hiện thao tác này.";
          case NOT_FOUND -> "Không tìm thấy tài nguyên.";
          case CONFLICT -> "Dữ liệu đang ở trạng thái không thể thực hiện thao tác.";
          case INTERNAL_SERVER_ERROR -> "Đã xảy ra lỗi nội bộ hệ thống.";
          default -> "Yêu cầu không thể hoàn tất.";
        };
    ProblemDetail problem = ProblemDetails.of(status, detail, mapStatusToCode(status));
    return ResponseEntity.status(status).headers(headers).body(problem);
  }

  @ExceptionHandler(BusinessException.class)
  public ResponseEntity<ProblemDetail> handleBusinessFailure(BusinessException failure) {
    HttpStatus status =
        switch (failure.code()) {
          case VALIDATION_FAILED -> HttpStatus.BAD_REQUEST;
          case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
          case FORBIDDEN, EMAIL_NOT_VERIFIED -> HttpStatus.FORBIDDEN;
          case NOT_FOUND -> HttpStatus.NOT_FOUND;
          case CONFLICT,
              INVALID_STATE,
              BOOKING_QUOTA_EXCEEDED,
              BOOKING_SLOT_TAKEN,
              DUPLICATE_IDENTITY ->
              HttpStatus.CONFLICT;
          case RATE_LIMITED, ACCOUNT_LOCKED -> HttpStatus.TOO_MANY_REQUESTS;
          case UPSTREAM_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
          default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    return ResponseEntity.status(status)
        .body(ProblemDetails.of(status, failure.getMessage(), failure.code()));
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

  @Override
  protected ResponseEntity<Object> handleNoResourceFoundException(
      NoResourceFoundException ex,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    ProblemDetail problem =
        ProblemDetails.of(HttpStatus.NOT_FOUND, "Không tìm thấy tài nguyên.", ErrorCode.NOT_FOUND);
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
  }

  @Override
  protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
      HttpMediaTypeNotSupportedException ex,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
        .body(
            ProblemDetails.of(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Content-Type không được hỗ trợ.",
                ErrorCode.UNSUPPORTED_MEDIA_TYPE));
  }

  @Override
  protected ResponseEntity<Object> handleMissingServletRequestParameter(
      MissingServletRequestParameterException ex,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    return ResponseEntity.badRequest()
        .body(
            ProblemDetails.of(
                HttpStatus.BAD_REQUEST, "Thiếu tham số bắt buộc.", ErrorCode.VALIDATION_FAILED));
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<Object> handleParameterTypeMismatch(
      MethodArgumentTypeMismatchException ex, WebRequest request) {
    return ResponseEntity.badRequest()
        .body(
            ProblemDetails.of(
                HttpStatus.BAD_REQUEST,
                "Kiểu dữ liệu tham số không hợp lệ.",
                ErrorCode.VALIDATION_FAILED));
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
      case METHOD_NOT_ALLOWED -> ErrorCode.METHOD_NOT_ALLOWED;
      case UNSUPPORTED_MEDIA_TYPE -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
      case NOT_ACCEPTABLE -> ErrorCode.NOT_ACCEPTABLE;
      case PAYLOAD_TOO_LARGE -> ErrorCode.PAYLOAD_TOO_LARGE;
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
