package com.doan1.identity.exception;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.api.ProblemDetails;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class IdentityExceptionHandler {
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ProblemDetail> invalidRequest(MethodArgumentNotValidException exception) {
    Map<String, String> errors =
        exception.getBindingResult().getFieldErrors().stream()
            .collect(
                Collectors.toMap(
                    FieldError::getField,
                    error ->
                        error.getDefaultMessage() == null
                            ? "Giá trị không hợp lệ."
                            : error.getDefaultMessage(),
                    (first, second) -> first,
                    LinkedHashMap::new));
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.BAD_REQUEST,
            "Vui lòng kiểm tra lại thông tin đã nhập.",
            ErrorCode.VALIDATION_FAILED);
    problem.setProperty("errors", errors);
    return ResponseEntity.badRequest().body(problem);
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ProblemDetail> requestFailure(ResponseStatusException exception) {
    String detail =
        exception.getReason() == null ? "Yêu cầu không thành công." : exception.getReason();
    ErrorCode code =
        CodedResponseStatusException.errorCodeOf(
            exception,
            switch (exception.getStatusCode().value()) {
              case 400 -> ErrorCode.VALIDATION_FAILED;
              case 401 -> ErrorCode.UNAUTHORIZED;
              case 403 -> ErrorCode.FORBIDDEN;
              case 404 -> ErrorCode.NOT_FOUND;
              case 409 -> ErrorCode.CONFLICT;
              case 429 -> ErrorCode.RATE_LIMITED;
              default -> ErrorCode.INTERNAL_ERROR;
            });
    ProblemDetail problem = ProblemDetails.of(exception.getStatusCode(), detail, code);
    return ResponseEntity.status(exception.getStatusCode()).body(problem);
  }

  @ExceptionHandler(com.doan1.identity.service.VerificationDeliveryException.class)
  public ResponseEntity<ProblemDetail> deliveryFailed(
      com.doan1.identity.service.VerificationDeliveryException failure) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(
            ProblemDetails.of(
                HttpStatus.SERVICE_UNAVAILABLE, failure.getMessage(), ErrorCode.INTERNAL_ERROR));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ProblemDetail> duplicateIdentity() {
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.CONFLICT,
            "Email, số điện thoại hoặc tên đăng nhập đã được sử dụng.",
            ErrorCode.DUPLICATE_IDENTITY);
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
  }
}
