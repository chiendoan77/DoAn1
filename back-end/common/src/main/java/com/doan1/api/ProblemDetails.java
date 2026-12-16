package com.doan1.api;

import java.util.Map;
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

  public static ProblemDetail of(HttpStatus status, ErrorCode code) {
    return of(status, defaultDetail(status), code);
  }

  public static ProblemDetail of(HttpStatusCode status, ErrorCode code) {
    return of(
        HttpStatus.valueOf(status.value()),
        defaultDetail(HttpStatus.valueOf(status.value())),
        code);
  }

  public static String defaultDetail(HttpStatus status) {
    return switch (status) {
      case BAD_REQUEST -> "Vui lòng kiểm tra lại thông tin đã nhập.";
      case UNAUTHORIZED -> "Bạn cần đăng nhập để thực hiện thao tác này.";
      case FORBIDDEN -> "Bạn không có quyền thực hiện thao tác này.";
      case NOT_FOUND -> "Không tìm thấy tài nguyên.";
      case CONFLICT -> "Yêu cầu không thể hoàn thành do xung đột với trạng thái hiện có.";
      case TOO_MANY_REQUESTS -> "Quá nhiều yêu cầu. Vui lòng thử lại sau.";
      case SERVICE_UNAVAILABLE -> "Dịch vụ hiện không khả dụng. Vui lòng thử lại sau.";
      case GATEWAY_TIMEOUT -> "Dịch vụ phản hồi quá lâu. Vui lòng thử lại sau.";
      default -> "Đã xảy ra lỗi nội bộ hệ thống.";
    };
  }

  public static Map<String, String> emptyErrors() {
    return Map.of();
  }
}
