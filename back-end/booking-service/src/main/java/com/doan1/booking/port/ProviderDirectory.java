package com.doan1.booking.port;

import com.doan1.booking.dto.response.ProviderDetailsResponse;
import java.util.UUID;

public interface ProviderDirectory {
  ProviderDetailsResponse getApprovedProvider(String categoryId, UUID providerId);
}
