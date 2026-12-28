export type Booking = {
  id: string;
  categoryId: string;
  categoryName: string;
  packageId: string | null;
  packageName: string | null;
  packagePrice: number | null;
  packageDurationMinutes: number | null;
  providerProfileId: string;
  providerName: string;
  customerName: string;
  scheduledAt: string;
  endAt?: string;
  address: string;
  description: string;
  status:
    | "REQUESTED"
    | "PENDING_ADMIN_REVIEW"
    | "ACCEPTED"
    | "REJECTED"
    | "COMPLETED"
    | "CANCELLED";
  cancelReason?: string | null;
  createdAt: string;
};

export type Review = {
  id: string;
  bookingId: string;
  reviewerRole: "CUSTOMER" | "PROVIDER";
  targetRole: "CUSTOMER" | "PROVIDER";
  rating: number;
  comment: string;
  createdAt: string;
  reviewerAccountId?: string;
  targetId?: string;
  hidden?: boolean;
  hiddenReason?: string | null;
  updatedAt?: string;
};
