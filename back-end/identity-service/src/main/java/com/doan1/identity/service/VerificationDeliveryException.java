package com.doan1.identity.service;

public final class VerificationDeliveryException extends RuntimeException {
  public VerificationDeliveryException() {
    super("Không thể gửi mã xác thực email. Vui lòng thử lại sau.");
  }
}
