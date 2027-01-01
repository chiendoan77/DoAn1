import { beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";

const apiRequest = vi.fn();
vi.mock("@/lib/client/api", () => ({
  apiRequest: (...args: unknown[]) => apiRequest(...args),
}));
vi.mock("next/link", () => ({
  default: ({
    children,
    href,
  }: {
    children: React.ReactNode;
    href: string;
  }) => <a href={href}>{children}</a>,
}));
vi.mock("next/navigation", () => {
  const router = { replace: vi.fn(), push: vi.fn() };
  return { useRouter: () => router };
});
vi.mock("@/shared/layout/site-header", () => ({
  SiteHeader: () => <header />,
}));
vi.mock("@/shared/ui/toast", () => ({
  useToast: () => ({ success: vi.fn(), error: vi.fn() }),
}));

import { HistoryPage } from "./history-page";

describe("booking history", () => {
  beforeEach(() => {
    apiRequest.mockReset();
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me")
        return { id: "customer-1", role: "CUSTOMER", fullName: "Lan" };
      if (path === "bookings/mine")
        return [
          {
            id: "booking-1",
            status: "REQUESTED",
            scheduledAt: "2027-01-15T10:00:00Z",
            address: "Hà Nội",
            description: "Dọn nhà",
            categoryName: "Dọn dẹp nhà",
            providerName: "Minh",
          },
        ];
      if (path === "reviews/mine") return [];
      if (path === "customer/profile")
        return {
          displayName: "Lan",
          phoneNumber: "0900000000",
          defaultAddress: "Hà Nội",
        };
      return {};
    });
  });

  it("renders a booking and confirms customer cancellation with a reason", async () => {
    const user = userEvent.setup();
    render(<HistoryPage />);
    expect(await screen.findByText("Dọn nhà")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Hủy lịch hẹn" }));
    expect(
      await screen.findByText(/Hủy yêu cầu đặt lịch\?/),
    ).toBeInTheDocument();
    await user.type(
      screen.getByRole("textbox", { name: /lý do/i }),
      "Tôi cần đổi kế hoạch hôm nay",
    );
    await user.click(screen.getByRole("button", { name: "Xác nhận hủy" }));
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "bookings/booking-1/cancel",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({ reason: "Tôi cần đổi kế hoạch hôm nay" }),
        }),
      ),
    );
  });

  function completedBooking(hidden = false) {
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "CUSTOMER", fullName: "Lan" };
      if (path === "bookings/mine")
        return [{
          id: "b1",
          status: "COMPLETED",
          scheduledAt: "2027-01-15T10:00:00Z",
          description: "Dọn nhà",
          providerName: "Minh",
        }];
      if (path === "reviews/mine")
        return [{ id: "r1", bookingId: "b1", rating: 4, comment: "Tốt", hidden }];
      return {};
    });
  }

  it("prefills the author's review and updates it without creating a second one", async () => {
    completedBooking();
    const user = userEvent.setup();
    render(<HistoryPage />);
    await user.click(await screen.findByRole("button", { name: "Sửa đánh giá" }));
    const comment = screen.getByLabelText("Nhận xét");
    expect(comment).toHaveValue("Tốt");
    expect(screen.getByLabelText("Số sao")).toHaveValue("4");
    await user.selectOptions(screen.getByLabelText("Số sao"), "5");
    await user.type(comment, " lắm");
    await user.click(screen.getByRole("button", { name: "Xem lại đánh giá" }));
    expect(screen.getByText(/có thể sửa đánh giá khi bài đang hiển thị/)).toBeVisible();
    await user.click(screen.getByRole("button", { name: "Lưu thay đổi" }));
    expect(apiRequest).toHaveBeenCalledWith("reviews/r1", {
      method: "PUT",
      body: JSON.stringify({ rating: 5, comment: "Tốt lắm" }),
    });
    expect(apiRequest).not.toHaveBeenCalledWith("reviews", expect.anything());
  });

  it("does not offer editing or a new review when the author’s review is hidden", async () => {
    completedBooking(true);
    render(<HistoryPage />);
    expect(await screen.findByText(/Đánh giá đang bị ẩn/)).toBeVisible();
    expect(screen.queryByRole("button", { name: /Sửa đánh giá|Đánh giá nhà cung cấp/ })).toBeNull();
  });

  it("keeps customer profile management separate from booking history", async () => {
    render(<HistoryPage />);

    expect(
      await screen.findByRole("heading", { name: "Lịch sử hoạt động" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "Hồ sơ khách hàng" }),
    ).not.toBeInTheDocument();
    expect(apiRequest).not.toHaveBeenCalledWith("customer/profile");
  });

  it("keeps provider profile management separate from booking history", async () => {
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me")
        return { id: "provider-1", role: "PROVIDER", fullName: "Minh" };
      if (path === "bookings/mine") return [];
      if (path === "reviews/mine") return [];
      return {};
    });

    render(<HistoryPage />);

    expect(
      await screen.findByRole("heading", { name: "Lịch sử hoạt động" }),
    ).toBeInTheDocument();
    expect(screen.queryByText("Hồ sơ nhà cung cấp")).not.toBeInTheDocument();
    expect(apiRequest).not.toHaveBeenCalledWith("provider/profile");
    expect(apiRequest).not.toHaveBeenCalledWith(
      "provider/applications",
      expect.anything(),
    );
  });
});
