package com.doan1.catalog.exception;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.api.ProblemDetails;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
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
public class CatalogExceptionHandler {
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
                exception.getReason() == null ? "Yêu cầu không thành công." : exception.getReason(),
                code));
  }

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
            "Vui lòng kiểm tra lại thông tin gói dịch vụ.",
            ErrorCode.VALIDATION_FAILED);
    problem.setProperty("errors", errors);
    return ResponseEntity.badRequest().body(problem);
  }

  @ExceptionHandler({
    OptimisticLockingFailureException.class,
    DataIntegrityViolationException.class
  })
  public ResponseEntity<ProblemDetail> concurrentOrInvalidWrite() {
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.CONFLICT,
            "The package changed concurrently or violates a data constraint.",
            ErrorCode.CONFLICT);
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
  }
}
