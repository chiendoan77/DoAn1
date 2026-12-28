export type Notification = {
  id: string;
  eventType: string;
  packageId: string | null;
  relatedId: string | null;
  relatedType: "PACKAGE" | "BOOKING" | "PROFILE" | "PROVIDER_CATEGORY" | null;
  message: string;
  createdAt: string;
};
