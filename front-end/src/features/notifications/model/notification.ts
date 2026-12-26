export type Notification = {
  id: string;
  eventType: string;
  packageId: string | null;
  relatedId: string | null;
  relatedType: "PACKAGE" | "BOOKING" | null;
  message: string;
  createdAt: string;
};
