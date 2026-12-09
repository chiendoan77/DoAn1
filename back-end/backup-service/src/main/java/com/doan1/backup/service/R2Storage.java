package com.doan1.backup.service;

import com.doan1.backup.config.BackupProperties;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.model.UploadPartResponse;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class R2Storage {
    private static final int PART_SIZE = 16 * 1024 * 1024;
    private static final long MULTIPART_THRESHOLD = 64L * 1024 * 1024;

    private final BackupProperties.R2 properties;

    public R2Storage(BackupProperties backupProperties) {
        this.properties = backupProperties.r2();
    }

    public String bucket() {
        return properties.bucket();
    }

    public S3Client openClient(boolean readOnly) {
        String accessKey = properties.accessKeyId();
        String secretKey = properties.secretAccessKey();
        if (readOnly) {
            boolean hasRestoreAccess = !properties.restoreAccessKeyId().isBlank();
            boolean hasRestoreSecret = !properties.restoreSecretAccessKey().isBlank();
            if (hasRestoreAccess != hasRestoreSecret) {
                throw new IllegalStateException("Both read-only R2 credentials must be configured together.");
            }
            if (hasRestoreAccess) {
                accessKey = properties.restoreAccessKeyId();
                secretKey = properties.restoreSecretAccessKey();
            }
        }

        String endpoint = properties.endpoint();
        if (endpoint.isBlank() && !properties.accountId().isBlank()) {
            endpoint = "https://" + properties.accountId() + ".r2.cloudflarestorage.com";
        }
        if (accessKey.isBlank() || secretKey.isBlank() || properties.bucket().isBlank() || endpoint.isBlank()) {
            throw new IllegalStateException("R2 is not fully configured.");
        }

        return S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(properties.region()))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    public List<S3Object> list(S3Client client, String prefix) {
        List<S3Object> objects = new ArrayList<>();
        client.listObjectsV2Paginator(ListObjectsV2Request.builder()
                        .bucket(bucket())
                        .prefix(prefix)
                        .build())
                .contents()
                .forEach(objects::add);
        return objects;
    }

    public HeadObjectResponse head(S3Client client, String key) {
        return client.headObject(HeadObjectRequest.builder().bucket(bucket()).key(key).build());
    }

    public boolean exists(S3Client client, String key) {
        try {
            head(client, key);
            return true;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                return false;
            }
            throw exception;
        }
    }

    public void upload(
            S3Client client,
            String key,
            Path file,
            String contentType,
            Map<String, String> metadata) throws IOException {
        long length = Files.size(file);
        if (length <= MULTIPART_THRESHOLD) {
            client.putObject(PutObjectRequest.builder()
                            .bucket(bucket())
                            .key(key)
                            .contentLength(length)
                            .contentType(contentType)
                            .metadata(metadata)
                            .build(),
                    RequestBody.fromFile(file));
            return;
        }
        multipartUpload(client, key, file, length, contentType, metadata);
    }

    public void uploadBytes(
            S3Client client,
            String key,
            byte[] content,
            String contentType) {
        client.putObject(PutObjectRequest.builder()
                        .bucket(bucket())
                        .key(key)
                        .contentLength((long) content.length)
                        .contentType(contentType)
                        .build(),
                RequestBody.fromBytes(content));
    }

    public void download(S3Client client, String key, Path destination) throws IOException {
        Files.createDirectories(destination.getParent());
        try (ResponseInputStream<GetObjectResponse> response = client.getObject(
                GetObjectRequest.builder().bucket(bucket()).key(key).build())) {
            Files.copy(response, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void multipartUpload(
            S3Client client,
            String key,
            Path file,
            long length,
            String contentType,
            Map<String, String> metadata) throws IOException {
        CreateMultipartUploadResponse created = client.createMultipartUpload(CreateMultipartUploadRequest.builder()
                .bucket(bucket())
                .key(key)
                .contentType(contentType)
                .metadata(metadata)
                .build());
        List<CompletedPart> parts = new ArrayList<>();
        try (InputStream input = Files.newInputStream(file)) {
            long remaining = length;
            int partNumber = 1;
            while (remaining > 0) {
                int size = (int) Math.min(PART_SIZE, remaining);
                byte[] bytes = input.readNBytes(size);
                if (bytes.length != size) {
                    throw new IOException("Backup file changed during multipart upload.");
                }
                UploadPartResponse uploaded = client.uploadPart(UploadPartRequest.builder()
                                .bucket(bucket())
                                .key(key)
                                .uploadId(created.uploadId())
                                .partNumber(partNumber)
                                .contentLength((long) size)
                                .build(),
                        RequestBody.fromBytes(bytes));
                parts.add(CompletedPart.builder()
                        .partNumber(partNumber)
                        .eTag(uploaded.eTag())
                        .build());
                remaining -= size;
                partNumber++;
            }
            client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                    .bucket(bucket())
                    .key(key)
                    .uploadId(created.uploadId())
                    .multipartUpload(CompletedMultipartUpload.builder().parts(parts).build())
                    .build());
        } catch (RuntimeException | IOException exception) {
            try {
                client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                        .bucket(bucket())
                        .key(key)
                        .uploadId(created.uploadId())
                        .build());
            } catch (RuntimeException abortFailure) {
                exception.addSuppressed(abortFailure);
            }
            throw exception;
        }
    }
}
