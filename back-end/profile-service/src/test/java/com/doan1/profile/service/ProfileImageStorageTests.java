package com.doan1.profile.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProfileImageStorageTests {
    @Test
    void sanitizesR2ErrorCodesBeforeLogging() {
        assertEquals("AccessDenied", ProfileImageStorage.safeErrorCode("AccessDenied"));
        assertEquals("Unauthorized", ProfileImageStorage.safeErrorCode("Unauthorized"));
        assertEquals("unknown", ProfileImageStorage.safeErrorCode("Access Denied\nsecret"));
        assertEquals("unknown", ProfileImageStorage.safeErrorCode("InternalCredential"));
        assertEquals("unknown", ProfileImageStorage.safeErrorCode("unexpected-provider-detail"));
    }

    @Test
    void explainsR2AuthenticationFailuresWithoutExposingProviderDetails() {
        assertEquals(
                "R2 từ chối xác thực ảnh (HTTP 401, mã Unauthorized). "
                        + "Kiểm tra tài khoản R2 và cặp S3 Access Key/Secret của Profile.",
                ProfileImageStorage.r2ErrorDetail(401, "Unauthorized"));
        assertEquals(
                "R2 từ chối xác thực ảnh (HTTP 401, mã unknown). "
                        + "Kiểm tra tài khoản R2 và cặp S3 Access Key/Secret của Profile.",
                ProfileImageStorage.r2ErrorDetail(401, "InternalCredential"));
    }

    @Test
    void detectsSupportedImageFromFileBytesInsteadOfSuppliedMimeType() {
        var image = new MockMultipartFile(
                "file", "image.txt", "text/plain", new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});

        assertEquals("image/png", ProfileImageStorage.validateImage(image).contentType());
    }

    @Test
    void rejectsUnsupportedContentEvenWhenFileClaimsAnImageMimeType() {
        var image = new MockMultipartFile("file", "image.png", "image/png", "not an image".getBytes());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> ProfileImageStorage.validateImage(image));

        assertEquals(415, exception.getStatusCode().value());
    }

    @Test
    void rejectsImagesOverFiveMegabytes() {
        var image = new MockMultipartFile(
                "file", "image.png", "image/png", new byte[ProfileImageStorage.MAX_FILE_SIZE + 1]);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> ProfileImageStorage.validateImage(image));

        assertEquals(413, exception.getStatusCode().value());
    }
}
