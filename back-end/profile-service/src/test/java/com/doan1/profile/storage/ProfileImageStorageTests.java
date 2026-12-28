package com.doan1.profile.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

import com.doan1.profile.config.ProfileImageProperties;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

class ProfileImageStorageTests {
  @Test
  void bothRolesShareOneBucketAndPublicOriginButKeepDistinctObjectKeys() {
    var r2 = new ProfileImageProperties.R2("a".repeat(32), "test-access", "test-secret");
    var storage =
        new ProfileImageStorage(
            new ProfileImageProperties(r2, "shared-images", "https://images.example.test/"));
    var account = UUID.randomUUID();
    var image = new MockMultipartFile("file", new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff});
    var client = mock(S3Client.class);
    var builder = mock(S3ClientBuilder.class, RETURNS_SELF);
    when(builder.build()).thenReturn(client);
    try (var s3 = mockStatic(S3Client.class)) {
      s3.when(S3Client::builder).thenReturn(builder);
      String customer = storage.uploadCustomerAvatar(account, image);
      String provider = storage.uploadProviderImage(account, image);
      var request = ArgumentCaptor.forClass(PutObjectRequest.class);
      verify(client, times(2)).putObject(request.capture(), any(RequestBody.class));
      var first = request.getAllValues().get(0);
      var second = request.getAllValues().get(1);
      assertEquals("shared-images", first.bucket());
      assertEquals(first.bucket(), second.bucket());
      assertTrue(first.key().matches("customers/[a-f0-9]{64}/profile-image"));
      assertEquals(first.key().replace("customers/", "providers/"), second.key());
      assertTrue(customer.startsWith("https://images.example.test/" + first.key() + "?v="));
      assertTrue(provider.startsWith("https://images.example.test/" + second.key() + "?v="));
    }
  }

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
    var image =
        new MockMultipartFile(
            "file",
            "image.txt",
            "text/plain",
            new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});

    assertEquals("image/png", ProfileImageStorage.validateImage(image).contentType());
  }

  @Test
  void rejectsUnsupportedContentEvenWhenFileClaimsAnImageMimeType() {
    var image = new MockMultipartFile("file", "image.png", "image/png", "not an image".getBytes());

    ResponseStatusException exception =
        assertThrows(ResponseStatusException.class, () -> ProfileImageStorage.validateImage(image));

    assertEquals(415, exception.getStatusCode().value());
  }

  @Test
  void rejectsImagesOverFiveMegabytes() {
    var image =
        new MockMultipartFile(
            "file", "image.png", "image/png", new byte[ProfileImageStorage.MAX_FILE_SIZE + 1]);

    ResponseStatusException exception =
        assertThrows(ResponseStatusException.class, () -> ProfileImageStorage.validateImage(image));

    assertEquals(413, exception.getStatusCode().value());
  }
}
