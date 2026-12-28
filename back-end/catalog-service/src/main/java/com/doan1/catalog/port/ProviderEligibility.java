package com.doan1.catalog.port;

import java.util.UUID;

public interface ProviderEligibility {
  UUID requireEligibleProvider(UUID accountId, String categoryId);
}
