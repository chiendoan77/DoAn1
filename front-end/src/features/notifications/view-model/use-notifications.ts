import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type { Notification } from "@/features/notifications/model/notification";
import { getCurrentAccount } from "@/shared/model/session";
import { listNotifications } from "../model/notifications";

export function useNotificationsViewModel() {
  const router = useRouter();
  const [notifications, setNotifications] = useState<Notification[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        await getCurrentAccount();
        const items = await listNotifications();
        if (active) setNotifications(items);
      } catch (cause) {
        if (cause instanceof Error && cause.message.includes("đăng nhập")) {
          router.replace("/login?next=/notifications");
          return;
        }
        if (active)
          setError(
            cause instanceof Error
              ? cause.message
              : "Không tải được thông báo.",
          );
      } finally {
        if (active) setLoading(false);
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [router]);

  const rows = notifications.map((notification) => {
    const isBooking = notification.relatedType === "BOOKING";
    return {
      ...notification,
      isBooking,
      href: isBooking
        ? "/history"
        : notification.packageId
          ? "/provider-dashboard/packages"
          : "/notifications",
    };
  });

  return { notifications: rows, loading, error };
}
