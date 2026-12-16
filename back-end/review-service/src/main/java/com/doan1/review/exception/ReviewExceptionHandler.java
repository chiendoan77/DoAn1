package com.doan1.review.exception;

import com.doan1.api.ErrorCode;
import com.doan1.api.ProblemDetails;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ReviewExceptionHandler {

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ProblemDetail> handleResponseStatus(ResponseStatusException exception) {
    ProblemDetail problem =
        ProblemDetails.of(
            exception.getStatusCode(),
            exception.getReason() == null ? "Yêu cầu không thành công." : exception.getReason(),
            ErrorCode.CONFLICT);
    return ResponseEntity.status(exception.getStatusCode()).body(problem);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException exception) {
    String detail =
        exception.getBindingResult().getFieldErrors().stream()
            .map(e -> e.getField() + ": " + e.getDefaultMessage())
            .collect(Collectors.joining("; "));
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.UNPROCESSABLE_ENTITY, detail, ErrorCode.VALIDATION_FAILED);
    return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(problem);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ProblemDetail> handleDataIntegrity() {
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.CONFLICT,
            "Đánh giá đã tồn tại hoặc vi phạm ràng buộc dữ liệu.",
            ErrorCode.CONFLICT);
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
  }
}
