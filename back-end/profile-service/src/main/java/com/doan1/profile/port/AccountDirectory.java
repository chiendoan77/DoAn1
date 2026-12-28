package com.doan1.profile.port;

import java.util.UUID;

public interface AccountDirectory {
  boolean isActive(UUID accountId);

  AccountStatusResponse fetchStatus(UUID accountId);

  record AccountStatusResponse(String status, String role) {}
}
