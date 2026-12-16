package com.doan1.catalog.exception;

import com.doan1.api.ErrorCode;
import com.doan1.api.ProblemDetails;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class CatalogExceptionHandler {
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
