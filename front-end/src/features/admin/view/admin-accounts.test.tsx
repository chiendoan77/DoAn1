import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";

const { apiRequest, success } = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  success: vi.fn(),
}));
vi.mock("@/lib/api", () => ({ apiRequest }));
vi.mock("next/navigation", () => {
  const router = { replace: vi.fn() };
  return { useRouter: () => router };
});
vi.mock("@/shared/components/site-header", () => ({
  SiteHeader: () => <header />,
}));
vi.mock("@/shared/ui/toast", () => ({ useToast: () => ({ success }) }));

import { AdminAccountsPage } from "./accounts-page";
import { AdminBookingsPage } from "./bookings-page";

describe("Admin account management", () => {
  beforeEach(() => {
    apiRequest.mockReset();
    success.mockReset();
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { id: "admin-1", role: "ADMIN" };
      if (path === "admin/users?page=0&size=20")
        return {
          content: [
            {
              id: "customer-1",
              email: "user@example.com",
              phoneNumber: "0900000000",
              username: "user",
              fullName: "Nguyễn An",
              role: "CUSTOMER",
              status: "ACTIVE",
              createdAt: "2026-01-01T00:00:00Z",
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 20,
        };
      return undefined;
    });
  });

  it("lists accounts and asks for a reason before suspending one", async () => {
    render(<AdminAccountsPage />);
    expect(await screen.findByText("Nguyễn An")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Tạm khóa" }));
    expect(await screen.findByText("Tạm khóa Nguyễn An?")).toBeInTheDocument();
    fireEvent.change(screen.getByRole("textbox", { name: "Lý do" }), {
      target: { value: "Xác minh vi phạm điều khoản" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Tạm khóa tài khoản" }));
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/users/customer-1/status",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({
            status: "SUSPENDED",
            reason: "Xác minh vi phạm điều khoản",
          }),
        }),
      ),
    );
  });

  it("searches only the loaded account page and matches Vietnamese names without diacritics", async () => {
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { id: "admin-1", role: "ADMIN" };
      if (path === "admin/users?page=0&size=20")
        return {
          content: [
            {
              id: "customer-1",
              email: "an@example.com",
              phoneNumber: "0900000000",
              username: "an",
              fullName: "Nguyễn An",
              role: "CUSTOMER",
              status: "ACTIVE",
              createdAt: "2026-01-01T00:00:00Z",
            },
            {
              id: "provider-1",
              email: "binh@example.com",
              phoneNumber: "0900000001",
              username: "binh",
              fullName: "Trần Bình",
              role: "PROVIDER",
              status: "ACTIVE",
              createdAt: "2026-01-01T00:00:00Z",
            },
          ],
          totalElements: 2,
          totalPages: 1,
          number: 0,
          size: 20,
        };
      return undefined;
    });

    render(<AdminAccountsPage />);
    const search = await screen.findByRole("searchbox", {
      name: "Tìm tài khoản trong trang này",
    });
    fireEvent.change(search, { target: { value: "nguyen an" } });

    expect(screen.getByText("Nguyễn An")).toBeInTheDocument();
    expect(screen.queryByText("Trần Bình")).not.toBeInTheDocument();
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
