package com.doan1.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

public final class ProblemDetails {

  private ProblemDetails() {}

  public static ProblemDetail of(HttpStatus status, String detail, ErrorCode code) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    if (code != null) {
      problem.setProperty("code", code.name());
    }
    return problem;
  }

  public static ProblemDetail of(HttpStatusCode status, String detail, ErrorCode code) {
    return of(HttpStatus.valueOf(status.value()), detail, code);
  }
}
