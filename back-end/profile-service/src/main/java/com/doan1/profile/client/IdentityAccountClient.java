package com.doan1.profile.client;

import com.doan1.client.IdentityAccountRestClient;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class IdentityAccountClient {
  private final IdentityAccountRestClient identity;

  public IdentityAccountClient(
      RestClient.Builder builder,
      @Value("${services.identity.url}") String identityUrl,
      @Value("${service.api-keys.identity:}") String apiKey) {
    this.identity = new IdentityAccountRestClient(builder, identityUrl, apiKey);
  }

  public boolean isActive(UUID accountId) {
    return "ACTIVE".equals(fetchStatus(accountId).status());
  }

  public boolean hasRole(UUID accountId, String role) {
    return role.equals(fetchStatus(accountId).role());
  }

  private AccountStatusResponse fetchStatus(UUID accountId) {
    if (!identity.hasConfiguredApiKey()) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Thiếu API key nội bộ tới Identity.");
    }
    try {
      AccountStatusResponse response =
          identity.getAccountResource(accountId, "status", AccountStatusResponse.class);
      if (response == null) {
        throw new ResponseStatusException(
            HttpStatus.BAD_GATEWAY, "Identity trả về trạng thái tài khoản không hợp lệ.");
      }
      return response;
    } catch (RestClientException exception) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Không thể xác minh tài khoản với Identity.");
    }
  }

  private record AccountStatusResponse(String status, String role) {}
}
