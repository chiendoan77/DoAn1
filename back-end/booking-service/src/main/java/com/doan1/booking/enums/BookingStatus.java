package com.doan1.booking.enums;

public enum BookingStatus {
  REQUESTED,
  PENDING_ADMIN_REVIEW,
  ACCEPTED,
  REJECTED,
  COMPLETED,
  CANCELLED;

  public boolean allowsProviderTransition(BookingStatus requested) {
    return switch (this) {
      case REQUESTED -> requested == ACCEPTED || requested == REJECTED;
      case ACCEPTED -> requested == COMPLETED;
      case PENDING_ADMIN_REVIEW, REJECTED, COMPLETED, CANCELLED -> false;
    };
  }

  public boolean canCancel() {
    return this == REQUESTED || this == PENDING_ADMIN_REVIEW || this == ACCEPTED;
  }
}
