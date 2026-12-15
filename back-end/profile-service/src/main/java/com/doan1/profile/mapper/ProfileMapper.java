package com.doan1.profile.mapper;

import com.doan1.profile.dto.response.CategoryResponse;
import com.doan1.profile.dto.response.InternalProviderResponse;
import com.doan1.profile.dto.response.OwnProviderProfileResponse;
import com.doan1.profile.dto.response.ProviderResponse;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.entity.ProviderProfileCategory;
import com.doan1.profile.enums.ProviderCategoryStatus;
import java.util.Comparator;
import java.util.List;

public final class ProfileMapper {
  private ProfileMapper() {}

  public static ProviderResponse toResponse(ProviderProfile profile) {
    List<CategoryResponse> categories = categories(profile, true);
    return new ProviderResponse(
        profile.getId(),
        profile.getFullName(),
        categories.stream().map(CategoryResponse::id).toList(),
        categories,
        profile.getAddress(),
        profile.getImageUrl(),
        profile.getDescription(),
        profile.getStatus(),
        profile.getRating(),
        profile.getReviewCount(),
        profile.isDemoFixture(),
        profile.getRejectionReason());
  }

  public static OwnProviderProfileResponse toOwnResponse(ProviderProfile profile) {
    List<CategoryResponse> categories = categories(profile, false);
    return new OwnProviderProfileResponse(
        profile.getId(),
        profile.getFullName(),
        profile.getPhoneNumber(),
        categories.stream().map(CategoryResponse::id).toList(),
        categories,
        profile.getAddress(),
        profile.getImageUrl(),
        profile.getDescription(),
        profile.getStatus(),
        profile.getRating(),
        profile.getReviewCount(),
        profile.isDemoFixture(),
        profile.getRejectionReason());
  }

  public static InternalProviderResponse toInternalResponse(ProviderProfile profile) {
    List<CategoryResponse> categories = categories(profile, true);
    return new InternalProviderResponse(
        profile.getId(),
        profile.getIdentityAccountId(),
        profile.getFullName(),
        categories.stream().map(CategoryResponse::id).toList(),
        categories,
        profile.getStatus().name());
  }

  private static List<CategoryResponse> categories(ProviderProfile profile, boolean approvedOnly) {
    return profile.getCategories().stream()
        .filter(
            category -> !approvedOnly || category.getStatus() == ProviderCategoryStatus.APPROVED)
        .sorted(Comparator.comparing(ProviderProfileCategory::getCategoryId))
        .map(
            category ->
                new CategoryResponse(
                    category.getCategoryId(), category.getStatus(), category.getRejectionReason()))
        .toList();
  }
}
