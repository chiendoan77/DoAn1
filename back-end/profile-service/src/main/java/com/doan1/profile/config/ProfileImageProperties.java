package com.doan1.profile.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "profile.images")
public record ProfileImageProperties(R2 r2, String bucket, String publicBaseUrl) {
  public record R2(String accountId, String accessKeyId, String secretAccessKey) {}
}
