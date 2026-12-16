package com.doan1.identity.exception;

import com.doan1.api.ErrorCode;
import com.doan1.api.ProblemDetails;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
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
    ProblemDetail problem =
        ProblemDetails.of(exception.getStatusCode(), detail, ErrorCode.CONFLICT);
    return ResponseEntity.status(exception.getStatusCode()).body(problem);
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
