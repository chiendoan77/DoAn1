package com.doan1.catalog.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CreatePackageRequest(
    @NotBlank(message = "Vui lòng chọn danh mục.")
        @Size(max = 40, message = "Danh mục không hợp lệ.")
        String categoryId,
    @NotBlank(message = "Vui lòng nhập tên gói.")
        @Size(max = 160, message = "Tên gói tối đa 160 ký tự.")
        String name,
    @NotBlank(message = "Vui lòng nhập mô tả gói.")
        @Size(max = 2000, message = "Mô tả gói tối đa 2000 ký tự.")
        String description,
    @NotNull(message = "Vui lòng nhập giá gói.")
        @DecimalMin(value = "1", message = "Giá gói phải từ 1 VND trở lên.")
        @Digits(
            integer = 10,
            fraction = 0,
            message = "Giá gói phải là số nguyên, tối đa 10 chữ số.")
        BigDecimal price,
    @NotNull(message = "Vui lòng nhập thời lượng.")
        @Min(value = 1, message = "Thời lượng tối thiểu là 1 phút.")
        @Max(value = 1440, message = "Thời lượng tối đa là 1440 phút.")
        Integer durationMinutes,
    @NotBlank(message = "Vui lòng nhập số điện thoại.")
        @Size(max = 32, message = "Số điện thoại tối đa 32 ký tự.")
        @Pattern(
            regexp = "^(?=(?:\\D*\\d){8,15}\\D*$)[+0-9() .-]{8,32}$",
            message =
                "Số điện thoại cần 8-15 chữ số; chỉ dùng số, dấu +, khoảng trắng, ngoặc, dấu chấm hoặc dấu gạch ngang.")
        String providerPhone) {}
