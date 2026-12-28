package com.doan1.backup.service;

import com.doan1.backup.config.BackupProperties;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.interceptor.Context;
import software.amazon.awssdk.core.interceptor.ExecutionAttributes;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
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
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.model.UploadPartResponse;

@Component
public class R2Storage {
  private static final int PART_SIZE = 16 * 1024 * 1024;
  private static final long MULTIPART_THRESHOLD = 64L * 1024 * 1024;

  private final BackupProperties.R2 properties;
  private final boolean imageBucket;

  // Also applies to the Admin fallback in DEC-028. Cloud-side permissions remain essential.
  private final ExecutionInterceptor readOnlyGuard =
      new ExecutionInterceptor() {
        @Override
        public void beforeExecution(
            Context.BeforeExecution context, ExecutionAttributes attributes) {
          var request = context.request();
          String target =
              switch (request) {
                case ListObjectsV2Request list -> list.bucket();
                case HeadObjectRequest head -> head.bucket();
                case GetObjectRequest get -> get.bucket();
                default -> null;
              };
          if (!bucket().equals(target)) {
            throw new IllegalStateException("R2_ACCESS_DENIED");
          }
        }
      };

  @org.springframework.beans.factory.annotation.Autowired
  public R2Storage(
      BackupProperties backupProperties,
      @org.springframework.beans.factory.annotation.Value("${PROFILE_IMAGE_PROVIDER_BUCKET:doan1}")
          String providerBucket,
      @org.springframework.beans.factory.annotation.Value("${PROFILE_IMAGE_CUSTOMER_BUCKET:doan1}")
          String customerBucket) {
    this(backupProperties.r2(), List.of(providerBucket, customerBucket));
    for (String code : warnings())
      org.slf4j.LoggerFactory.getLogger(R2Storage.class)
          .warn("Backup R2 configuration warning {}", code);
  }

  List<String> warnings() {
    var warnings = new ArrayList<String>();
    if (imageBucket) warnings.add("R2_IMAGE_BUCKET_CONFLICT");
    if (blank(properties.restoreAccessKeyId())
        || blank(properties.restoreSecretAccessKey())
        || properties.restoreAccessKeyId().equals(properties.accessKeyId())
        || properties.restoreSecretAccessKey().equals(properties.secretAccessKey())) {
      warnings.add("R2_RESTORE_KEY_NOT_SEPARATE");
    }
    return List.copyOf(warnings);
  }

  private R2Storage(BackupProperties.R2 properties, List<String> imageBuckets) {
    this.properties = properties;
    this.imageBucket =
        !blank(bucket())
            && imageBuckets.stream()
                .anyMatch(name -> bucket().trim().equalsIgnoreCase(name.trim()));
  }

  void requireBackupBucket() {
    if (imageBucket) throw new IllegalStateException("R2_IMAGE_BUCKET_CONFLICT");
  }

  public static R2Storage recoveryReader(
      String account, String endpoint, String bucket, String region, String access, String secret) {
    if (blank(access) || blank(secret)) {
      throw new IllegalArgumentException("Missing read-only R2 credentials.");
    }
    return new R2Storage(
        new BackupProperties.R2(account, "", "", access, secret, bucket, endpoint, region),
        List.of());
  }

  String origin() {
    return blank(properties.endpoint())
        ? "https://" + properties.accountId() + ".r2.cloudflarestorage.com"
        : properties.endpoint();
  }

  public String bucket() {
    return properties.bucket();
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  public static URI checkedEndpoint(String endpoint) {
    try {
      URI uri = URI.create(endpoint);
      if ("https".equalsIgnoreCase(uri.getScheme())
          && uri.getHost() != null
          && uri.getUserInfo() == null
          && uri.getQuery() == null
          && uri.getFragment() == null
          && (uri.getPath().isEmpty() || uri.getPath().equals("/"))) return uri;
    } catch (IllegalArgumentException invalid) {
      // Never include a potentially sensitive URL in diagnostics.
    }
    throw new IllegalArgumentException("Invalid R2_ENDPOINT. Use HTTPS.");
  }

  S3ClientBuilder clientBuilder() {
    return S3Client.builder();
  }

  public S3Client openClient(boolean readOnly) {
    if (!readOnly) requireBackupBucket();
    String accessKey = properties.accessKeyId();
    String secretKey = properties.secretAccessKey();
    if (readOnly) {
      boolean hasRestoreAccess = !blank(properties.restoreAccessKeyId());
      boolean hasRestoreSecret = !blank(properties.restoreSecretAccessKey());
      if (hasRestoreAccess != hasRestoreSecret) {
        throw new IllegalStateException("R2_CONFIGURATION_INVALID");
      }
      if (hasRestoreAccess) {
        accessKey = properties.restoreAccessKeyId();
        secretKey = properties.restoreSecretAccessKey();
      }
    }

    if (blank(accessKey)
        || blank(secretKey)
        || blank(properties.bucket())
        || blank(properties.region())
        || (blank(properties.endpoint())
            && (blank(properties.accountId())
                || !properties.accountId().matches("[a-zA-Z0-9-]+")))) {
      throw new IllegalStateException("R2_CONFIGURATION_INVALID");
    }

    var builder = clientBuilder();
    if (readOnly)
      builder.overrideConfiguration(config -> config.addExecutionInterceptor(readOnlyGuard));
    return builder
        .endpointOverride(checkedEndpoint(origin()))
        .region(Region.of(properties.region()))
        .credentialsProvider(
            StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
        .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
        .build();
  }

  public List<S3Object> list(S3Client client, String prefix) {
    List<S3Object> objects = new ArrayList<>();
    client
        .listObjectsV2Paginator(
            ListObjectsV2Request.builder().bucket(bucket()).prefix(prefix).build())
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
      S3Client client, String key, Path file, String contentType, Map<String, String> metadata)
      throws IOException {
    long length = Files.size(file);
    if (length <= MULTIPART_THRESHOLD) {
      client.putObject(
          PutObjectRequest.builder()
              .ifNoneMatch("*")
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

  void uploadBytes(
      S3Client client,
      String key,
      byte[] content,
      String contentType,
      Map<String, String> metadata) {
    put(client, key, content, contentType, metadata, null);
  }

  void writeManifest(
      S3Client client, byte[] content, Map<String, String> metadata, String previousETag) {
    put(
        client,
        "metadata/binlog-manifest.json",
        content,
        "application/json",
        metadata,
        previousETag);
  }

  private void put(
      S3Client client,
      String key,
      byte[] content,
      String contentType,
      Map<String, String> metadata,
      String previousETag) {
    var request = PutObjectRequest.builder();
    if (previousETag == null) request.ifNoneMatch("*");
    else request.ifMatch(previousETag);
    client.putObject(
        request
            .metadata(metadata)
            .bucket(bucket())
            .key(key)
            .contentLength((long) content.length)
            .contentType(contentType)
            .build(),
        RequestBody.fromBytes(content));
  }

  public void download(S3Client client, String key, Path destination) throws IOException {
    Files.createDirectories(destination.getParent());
    try (ResponseInputStream<GetObjectResponse> response =
        client.getObject(GetObjectRequest.builder().bucket(bucket()).key(key).build())) {
      Files.copy(response, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
  }

  private void multipartUpload(
      S3Client client,
      String key,
      Path file,
      long length,
      String contentType,
      Map<String, String> metadata)
      throws IOException {
    CreateMultipartUploadResponse created =
        client.createMultipartUpload(
            CreateMultipartUploadRequest.builder()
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
        UploadPartResponse uploaded =
            client.uploadPart(
                UploadPartRequest.builder()
                    .bucket(bucket())
                    .key(key)
                    .uploadId(created.uploadId())
                    .partNumber(partNumber)
                    .contentLength((long) size)
                    .build(),
                RequestBody.fromBytes(bytes));
        parts.add(CompletedPart.builder().partNumber(partNumber).eTag(uploaded.eTag()).build());
        remaining -= size;
        partNumber++;
      }
      client.completeMultipartUpload(
          CompleteMultipartUploadRequest.builder()
              .ifNoneMatch("*")
              .bucket(bucket())
              .key(key)
              .uploadId(created.uploadId())
              .multipartUpload(CompletedMultipartUpload.builder().parts(parts).build())
              .build());
    } catch (RuntimeException | IOException exception) {
      try {
        client.abortMultipartUpload(
            AbortMultipartUploadRequest.builder()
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
