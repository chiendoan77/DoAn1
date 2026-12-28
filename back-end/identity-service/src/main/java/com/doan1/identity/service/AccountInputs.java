package com.doan1.identity.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import java.nio.charset.StandardCharsets;

final class AccountInputs {
  private AccountInputs() {}

  /** BCrypt chỉ dùng 72 byte đầu; chặn sớm thay vì để mật khẩu bị cắt hoặc lỗi 500. */
  static void requirePasswordWithinBcryptLimit(String password) {
    if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
      throw new BusinessException(
          ErrorCode.VALIDATION_FAILED, "Mật khẩu không được vượt quá 72 byte.");
    }
  }

  static String normalizePhone(String phoneNumber) {
    return phoneNumber.replaceAll("[\\s()-]", "");
  }
}
