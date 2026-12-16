package com.doan1.notification.exception;

import com.doan1.api.ErrorCode;
import com.doan1.api.ProblemDetails;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class NotificationExceptionHandler {
  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ProblemDetail> failure(ResponseStatusException exception) {
    ProblemDetail problem =
        ProblemDetails.of(
            exception.getStatusCode(),
            exception.getReason() == null ? "Yêu cầu không thành công." : exception.getReason(),
            ErrorCode.CONFLICT);
    return ResponseEntity.status(exception.getStatusCode()).body(problem);
  }
}
