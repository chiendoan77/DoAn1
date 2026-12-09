package com.doan1.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VerifyEmailRequest(
        @NotBlank(message = "Email không được để trống.")
        @Email(message = "Email không đúng định dạng.")
        @Size(max = 320, message = "Email không được vượt quá 320 ký tự.")
        String email,
        @NotBlank(message = "Mã xác thực không được để trống.")
        @Pattern(regexp = "^[0-9]{8}$", message = "Mã xác thực phải gồm đúng 8 chữ số.")
        String code) {
}
