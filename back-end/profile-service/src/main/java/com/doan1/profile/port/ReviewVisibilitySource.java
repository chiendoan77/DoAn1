package com.doan1.profile.port;

import com.doan1.api.PageResponse;
import java.util.UUID;

public interface ReviewVisibilitySource {
  PageResponse<ReviewVisibilityItem> providerVisibility(int page, int size);

  record ReviewVisibilityItem(UUID reviewId, UUID targetId, int rating, boolean hidden) {}
}
