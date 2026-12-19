package com.doan1.api;

import org.springframework.http.HttpStatusCode;
import org.springframework.web.server.ResponseStatusException;

public class CodedResponseStatusException extends ResponseStatusException {
  private final ErrorCode errorCode;

  public CodedResponseStatusException(
      HttpStatusCode status, String reason, ErrorCode errorCode) {
    super(status, reason);
    this.errorCode = errorCode;
  }

  public ErrorCode errorCode() {
    return errorCode;
  }

  public static ErrorCode errorCodeOf(
      ResponseStatusException exception, ErrorCode fallback) {
    return exception instanceof CodedResponseStatusException coded
        ? coded.errorCode()
        : fallback;
  }
}
