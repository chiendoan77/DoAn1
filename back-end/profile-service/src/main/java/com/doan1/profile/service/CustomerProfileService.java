package com.doan1.profile.service;

import com.doan1.profile.dto.request.CustomerProfileRequest;
import com.doan1.profile.dto.response.CustomerProfileResponse;
import com.doan1.profile.entity.CustomerProfile;
import com.doan1.profile.repository.CustomerProfileRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CustomerProfileService {
  private final CustomerProfileRepository customerProfiles;
  private final Clock clock;

  public CustomerProfileService(CustomerProfileRepository customerProfiles, Clock clock) {
    this.customerProfiles = customerProfiles;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public CustomerProfileResponse customerProfile(UUID accountId) {
    return customerProfiles
        .findById(accountId)
        .map(CustomerProfileService::customerResponse)
        .orElseThrow(
            () ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Hồ sơ khách hàng chưa được tạo."));
  }

  @Transactional
  public CustomerProfileResponse updateCustomerProfile(
      UUID accountId, CustomerProfileRequest input) {
    CustomerProfile profile =
        customerProfiles
            .findById(accountId)
            .orElseGet(
                () ->
                    new CustomerProfile(
                        accountId,
                        input.displayName().trim(),
                        input.phoneNumber().trim(),
                        input.defaultAddress().trim(),
                        clock.instant()));
    profile.update(
        input.displayName().trim(),
        input.phoneNumber().trim(),
        input.defaultAddress().trim(),
        input.avatarUrl() == null || input.avatarUrl().isBlank() ? null : input.avatarUrl().trim(),
        clock.instant());
    return customerResponse(customerProfiles.save(profile));
  }

  private static CustomerProfileResponse customerResponse(CustomerProfile profile) {
    return new CustomerProfileResponse(
        profile.getDisplayName(),
        profile.getPhoneNumber(),
        profile.getDefaultAddress(),
        profile.getUpdatedAt(),
        profile.getAvatarUrl());
  }
}
