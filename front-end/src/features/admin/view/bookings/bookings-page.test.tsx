import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";

const { apiRequest } = vi.hoisted(() => ({ apiRequest: vi.fn() }));
vi.mock("@/lib/client/api", () => ({ apiRequest }));
vi.mock("next/navigation", () => {
  const router = { replace: vi.fn() };
  return { useRouter: () => router };
});
vi.mock("@/shared/layout/site-header", () => ({
  SiteHeader: () => <header />,
}));

import { AdminBookingsPage } from "./bookings-page";

describe("Admin booking management", () => {
  beforeEach(() => {
    apiRequest.mockReset();
  });

  it("lists bookings and applies the selected status filter", async () => {
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { id: "admin-1", role: "ADMIN" };
      if (path === "admin/bookings?page=0&size=21&status=COMPLETED")
        return [
          {
            id: "booking-12345678",
            categoryName: "Dọn dẹp",
            packageName: "Gói cơ bản",
            customerName: "Nguyễn An",
            providerName: "Trần Bình",
            scheduledAt: "2026-01-01T00:00:00Z",
            address: "Hà Nội",
            status: "COMPLETED",
          },
          {
            id: "booking-87654321",
            categoryName: "Sửa chữa",
            packageName: "Gói khác",
            customerName: "Lê Hoa",
            providerName: "Phạm Nam",
            scheduledAt: "2026-01-01T00:00:00Z",
            address: "Đà Nẵng",
            status: "COMPLETED",
          },
        ];
      return [];
    });
    render(<AdminBookingsPage />);
    fireEvent.change(await screen.findByLabelText("Trạng thái"), {
      target: { value: "COMPLETED" },
    });
    expect(await screen.findAllByText("booking-")).toHaveLength(2);
    fireEvent.change(
      screen.getByRole("searchbox", { name: "Tìm lịch hẹn trong trang này" }),
      {
        target: { value: "tran binh" },
      },
    );
    expect(screen.getByText("Trần Bình")).toBeInTheDocument();
    expect(screen.queryByText("Lê Hoa")).not.toBeInTheDocument();
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/bookings?page=0&size=21&status=COMPLETED",
      ),
    );
  });

  it("lets Admin approve a booking held for repeat-booking review", async () => {
    let reviewPending = true;
    apiRequest.mockImplementation(
      async (path: string, options?: { method?: string }) => {
        if (path === "me") return { id: "admin-1", role: "ADMIN" };
        if (path === "admin/bookings/booking-repeat-1/review-context")
          return {
            pendingBooking: {
              id: "booking-repeat-1",
              status: "PENDING_ADMIN_REVIEW",
              customerName: "Nguyễn An",
              categoryName: "Dọn dẹp",
              description: "Yêu cầu thứ hai",
              address: "Hà Nội",
              scheduledAt: "2026-01-02T00:00:00Z",
            },
            previousOpenBooking: {
              id: "booking-first-1",
              status: "REQUESTED",
              categoryName: "Dọn dẹp",
              description: "Yêu cầu trước",
              scheduledAt: "2026-01-01T00:00:00Z",
            },
          };
        if (path === "admin/bookings?page=0&size=21")
          return reviewPending
            ? [
                {
                  id: "booking-repeat-1",
                  categoryName: "Dọn dẹp",
                  packageName: "Gói cơ bản",
                  customerName: "Nguyễn An",
                  providerName: "Trần Bình",
                  scheduledAt: "2026-01-01T00:00:00Z",
                  address: "Hà Nội",
                  status: "PENDING_ADMIN_REVIEW",
                },
              ]
            : [];
        if (
          path === "admin/bookings/booking-repeat-1/review" &&
          options?.method === "PATCH"
        ) {
          reviewPending = false;
          return { status: "REQUESTED" };
        }
        return [];
      },
    );
    render(<AdminBookingsPage />);
    fireEvent.click(await screen.findByRole("button", { name: "Xem xét" }));
    expect(await screen.findByText("Yêu cầu trước")).toBeInTheDocument();
    fireEvent.click(await screen.findByRole("button", { name: "Duyệt" }));
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/bookings/booking-repeat-1/review",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({ decision: "APPROVE" }),
        }),
      ),
    );
  });
});
