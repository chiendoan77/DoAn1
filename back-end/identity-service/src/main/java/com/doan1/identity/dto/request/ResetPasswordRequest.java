package com.doan1.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
    @NotBlank String token,
    @NotBlank @Size(min = 8, max = 128, message = "Mật khẩu mới phải từ 8 đến 128 ký tự.")
        String newPassword) {}
