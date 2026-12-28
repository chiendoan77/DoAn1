package com.doan1.booking.port;

import com.doan1.booking.dto.response.PackageDetailsResponse;
import java.util.UUID;

public interface BookingCatalog {
  PackageDetailsResponse getApprovedPackage(UUID packageId);

  String getCategoryName(String categoryId);
}
