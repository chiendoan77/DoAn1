import { renderHook, waitFor } from "@testing-library/react";
import { beforeEach, expect, it, vi } from "vitest";
import { getCurrentAccount } from "@/shared/model/session";
import { listNotifications } from "../model/notifications";
import { useNotificationsViewModel } from "./use-notifications";

const router = { replace: vi.fn() };
vi.mock("next/navigation", () => ({ useRouter: () => router }));
vi.mock("@/shared/model/session", () => ({ getCurrentAccount: vi.fn() }));
vi.mock("../model/notifications", () => ({ listNotifications: vi.fn() }));

const account = {
  id: "1",
  username: "user",
  fullName: "Test",
  email: "test@example.com",
  phoneNumber: "0123456789",
};
beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(getCurrentAccount).mockResolvedValue({
    ...account,
    role: "CUSTOMER",
  });
});

it("directs all four shared Admin inbox items to their review screens", async () => {
  vi.mocked(getCurrentAccount).mockResolvedValueOnce({
    ...account,
    role: "ADMIN",
  });
  const types = ["BOOKING", "PROFILE", "PROVIDER_CATEGORY", "PACKAGE"] as const;
  vi.mocked(listNotifications).mockResolvedValueOnce(
    types.map((relatedType) => ({
      id: relatedType,
      relatedType,
      eventType: "event",
      packageId: null,
      relatedId: "id",
      message: "Chờ duyệt",
      createdAt: "2026-12-29",
    })),
  );
  const { result } = renderHook(useNotificationsViewModel);
  await waitFor(() => expect(result.current.loading).toBe(false));
  expect(result.current.notifications.map((row) => row.href)).toEqual([
    "/admin/bookings",
    "/admin/providers",
    "/admin/providers",
    "/admin/packages",
  ]);
});

it("links booking, package and general notifications to the appropriate page", async () => {
  const item = {
    eventType: "event",
    message: "Đã cập nhật",
    createdAt: "2026-12-24",
    relatedId: null,
  };
  vi.mocked(listNotifications).mockResolvedValueOnce([
    { ...item, id: "1", relatedType: "BOOKING", packageId: "package-1" },
    { ...item, id: "2", relatedType: "PACKAGE", packageId: "package-1" },
    { ...item, id: "3", relatedType: null, packageId: null },
  ]);
  const { result } = renderHook(useNotificationsViewModel);
  expect(result.current.loading).toBe(true);
  await waitFor(() => expect(result.current.loading).toBe(false));
  expect(result.current.notifications.map((row) => row.href)).toEqual([
    "/history",
    "/provider-dashboard/packages",
    "/notifications",
  ]);
});

it("redirects an expired session before loading private notifications", async () => {
  vi.mocked(getCurrentAccount).mockRejectedValueOnce(
    new Error("Cần đăng nhập"),
  );
  const { result } = renderHook(useNotificationsViewModel);
  await waitFor(() => expect(result.current.loading).toBe(false));
  expect(router.replace).toHaveBeenCalledWith("/login?next=/notifications");
  expect(listNotifications).not.toHaveBeenCalled();
});
