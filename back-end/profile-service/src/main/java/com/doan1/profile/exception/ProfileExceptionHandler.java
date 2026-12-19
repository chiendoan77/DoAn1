package com.doan1.profile.exception;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.api.ProblemDetails;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class ProfileExceptionHandler {
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ProblemDetail> uploadTooLarge(MaxUploadSizeExceededException exception) {
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.PAYLOAD_TOO_LARGE,
            "Ảnh không được vượt quá 5 MB.",
            ErrorCode.PAYLOAD_TOO_LARGE);
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(problem);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ProblemDetail> invalidRequest(MethodArgumentNotValidException exception) {
    Map<String, String> errors =
        exception.getBindingResult().getFieldErrors().stream()
            .collect(
                Collectors.toMap(
                    error -> error.getField(),
                    error ->
                        error.getDefaultMessage() == null
                            ? "Giá trị không hợp lệ."
                            : error.getDefaultMessage(),
                    (first, second) -> first,
                    LinkedHashMap::new));
    ProblemDetail problem =
        ProblemDetails.of(
            HttpStatus.BAD_REQUEST,
            "Vui lòng kiểm tra lại thông tin.",
            ErrorCode.VALIDATION_FAILED);
    problem.setProperty("errors", errors);
    return ResponseEntity.badRequest().body(problem);
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ProblemDetail> failure(ResponseStatusException exception) {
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
        ProblemDetails.of(
            exception.getStatusCode(),
            exception.getReason() == null ? "Yêu cầu không thành công." : exception.getReason(),
            code);
    return ResponseEntity.status(exception.getStatusCode()).body(problem);
  }
}
