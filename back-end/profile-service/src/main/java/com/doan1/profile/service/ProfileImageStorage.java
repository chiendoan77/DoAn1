package com.doan1.profile.service;

import com.doan1.profile.config.ProfileImageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

@Service
public class ProfileImageStorage {
    static final int MAX_FILE_SIZE = 5 * 1024 * 1024;

    private static final Logger log = LoggerFactory.getLogger(ProfileImageStorage.class);
    private static final String CACHE_CONTROL = "public, max-age=300, must-revalidate";
    private static final Set<String> SAFE_R2_ERROR_CODES = Set.of(
            "AccessDenied", "ExpiredToken", "InternalError", "InvalidAccessKeyId", "InvalidToken",
            "NoSuchBucket", "RequestTimeTooSkewed", "ServiceUnavailable", "SignatureDoesNotMatch",
            "SlowDown", "Unauthorized");

    private final ProfileImageProperties properties;

    public ProfileImageStorage(ProfileImageProperties properties) {
        this.properties = properties;
    }

    public String uploadCustomerAvatar(UUID accountId, MultipartFile file) {
        return upload(accountId, file, "customers", properties.customer());
    }

    public String uploadProviderImage(UUID accountId, MultipartFile file) {
        return upload(accountId, file, "providers", properties.provider());
    }

    private String upload(UUID accountId, MultipartFile file, String prefix, ProfileImageProperties.Bucket bucket) {
        ImagePayload image = validateImage(file);
        String accountIdHash = sha256(accountId.toString());
        String key = prefix + "/" + accountIdHash + "/profile-image";
        String r2AccountId = configured(properties.r2().accountId());
        if (!r2AccountId.matches("[0-9a-fA-F]{32}")) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cấu hình tài khoản lưu trữ ảnh không hợp lệ.");
        }
        String endpoint = "https://" + r2AccountId + ".r2.cloudflarestorage.com";
        String accessKeyId = configured(properties.r2().accessKeyId());
        String secretAccessKey = configured(properties.r2().secretAccessKey());
        String bucketName = configured(bucket.name());
        String publicBaseUrl = validatePublicBaseUrl(bucket.publicBaseUrl());

        try (S3Client client = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of("auto"))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build()) {
            client.putObject(PutObjectRequest.builder()
                            .bucket(bucketName)
                            .key(key)
                            .contentLength((long) image.bytes().length)
                            .contentType(image.contentType())
                            .cacheControl(CACHE_CONTROL)
                            .build(),
                    RequestBody.fromBytes(image.bytes()));
        } catch (S3Exception exception) {
            String errorCode = exception.awsErrorDetails() == null
                    ? null
                    : exception.awsErrorDetails().errorCode();
            String safeErrorCode = safeErrorCode(errorCode);
            log.warn("Profile image upload rejected by R2: status={}, code={}",
                    exception.statusCode(), safeErrorCode);
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, r2ErrorDetail(exception.statusCode(), safeErrorCode));
        } catch (SdkException exception) {
            log.warn("Profile image upload failed: {}", exception.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Không kết nối được R2 khi lưu ảnh. Hãy thử lại; nếu lỗi tiếp diễn, kiểm tra kết nối của Profile service tới R2.");
        }

        return publicBaseUrl + "/" + key + "?v=" + UUID.randomUUID();
    }

    static ImagePayload validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng chọn ảnh để tải lên.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Ảnh không được vượt quá 5 MB.");
        }

        final byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không thể đọc ảnh tải lên.");
        }
        if (bytes.length > MAX_FILE_SIZE) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Ảnh không được vượt quá 5 MB.");
        }

        String contentType = detectContentType(bytes);
        if (contentType == null) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "Chỉ chấp nhận ảnh JPEG, PNG hoặc WebP.");
        }
        return new ImagePayload(bytes, contentType);
    }

    static String safeErrorCode(String errorCode) {
        return errorCode != null && SAFE_R2_ERROR_CODES.contains(errorCode)
                ? errorCode
                : "unknown";
    }

    static String r2ErrorDetail(int status, String errorCode) {
        String code = safeErrorCode(errorCode);
        String diagnostic = "(HTTP " + status + ", mã " + code + ")";
        if (status == 401 || code.equals("Unauthorized") || code.equals("InvalidAccessKeyId")
                || code.equals("SignatureDoesNotMatch") || code.equals("InvalidToken")
                || code.equals("ExpiredToken")) {
            return "R2 từ chối xác thực ảnh " + diagnostic
                    + ". Kiểm tra tài khoản R2 và cặp S3 Access Key/Secret của Profile.";
        }
        if (status == 403 || code.equals("AccessDenied")) {
            return "R2 từ chối quyền ghi ảnh " + diagnostic
                    + ". Kiểm tra quyền Object Write cho bucket ảnh.";
        }
        if (status == 404 || code.equals("NoSuchBucket")) {
            return "Không tìm thấy bucket ảnh trên R2 " + diagnostic
                    + ". Kiểm tra tên bucket cấu hình cho vai trò này.";
        }
        return "R2 từ chối lưu ảnh " + diagnostic + ".";
    }

    private static String detectContentType(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                && (bytes[4] & 0xff) == 0x0d && (bytes[5] & 0xff) == 0x0a
                && (bytes[6] & 0xff) == 0x1a && (bytes[7] & 0xff) == 0x0a) {
            return "image/png";
        }
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private static String configured(String value) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình lưu trữ ảnh.");
        }
        return value.trim();
    }

    private static String validatePublicBaseUrl(String value) {
        String baseUrl = configured(value).replaceAll("/+$", "");
        URI uri;
        try {
            uri = URI.create(baseUrl);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cấu hình URL ảnh công khai không hợp lệ.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cấu hình URL ảnh công khai không hợp lệ.");
        }
        return baseUrl;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    record ImagePayload(byte[] bytes, String contentType) {}
}
