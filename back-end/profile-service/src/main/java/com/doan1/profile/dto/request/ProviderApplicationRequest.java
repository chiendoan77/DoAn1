package com.doan1.profile.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ProviderApplicationRequest(
        @NotBlank(message = "Vui lòng nhập tên nhà cung cấp.")
        @Size(max = 120, message = "Tên nhà cung cấp tối đa 120 ký tự.") String fullName,
        @NotBlank(message = "Vui lòng nhập số điện thoại.")
        @Size(max = 32, message = "Số điện thoại tối đa 32 ký tự.")
        @Pattern(regexp = "^(?=(?:\\D*\\d){8,15}\\D*$)[+0-9() .-]{8,32}$",
                message = "Số điện thoại cần 8-15 chữ số; chỉ dùng số, dấu +, khoảng trắng, ngoặc, dấu chấm hoặc dấu gạch ngang.")
        String phoneNumber,
        @NotEmpty @Size(max = 2) List<@NotBlank @Pattern(regexp = "cleaning|repair") String> categoryIds,
        @NotBlank @Size(max = 500) String address,
        @NotBlank @Pattern(regexp = "https://.+") @Size(max = 2048) String imageUrl,
        @NotBlank @Size(max = 1000) String description) {
}
