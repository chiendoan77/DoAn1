package com.doan1.booking.exception;

import com.doan1.api.ErrorCode;
import com.doan1.api.ProblemDetails;
import com.doan1.api.CodedResponseStatusException;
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
import org.springframework.web.server.ResponseStatusException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class BookingExceptionHandler {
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
            "Vui lòng kiểm tra lại thông tin đặt lịch.",
            ErrorCode.VALIDATION_FAILED);
    problem.setProperty("errors", errors);
    return ResponseEntity.badRequest().body(problem);
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ProblemDetail> requestFailure(ResponseStatusException exception) {
    String detail =
        exception.getReason() == null
            ? "Yêu cầu đặt lịch không thành công."
            : exception.getReason();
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
    ProblemDetail problem =
        ProblemDetails.of(exception.getStatusCode(), detail, code);
    return ResponseEntity.status(exception.getStatusCode()).body(problem);
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  public ResponseEntity<ProblemDetail> concurrentUpdate(
      OptimisticLockingFailureException exception) {
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.CONFLICT,
            "Lịch hẹn đã được cập nhật bởi yêu cầu khác. Vui lòng tải lại.",
            ErrorCode.CONFLICT);
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ProblemDetail> duplicateBooking(DataIntegrityViolationException exception) {
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.CONFLICT,
            "Yêu cầu đặt lịch trùng hoặc dữ liệu không hợp lệ.",
            ErrorCode.BOOKING_SLOT_TAKEN);
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
  }
}
