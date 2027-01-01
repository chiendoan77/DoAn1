import type { Notification } from "@/features/notifications/model/notification";
import { apiRequest } from "@/lib/client/api";

export function listNotifications() {
  return apiRequest<Notification[]>("notifications/mine");
}
