import { Notification, apiRequest } from "@/lib/api";

export function listNotifications() {
  return apiRequest<Notification[]>("notifications/mine");
}
