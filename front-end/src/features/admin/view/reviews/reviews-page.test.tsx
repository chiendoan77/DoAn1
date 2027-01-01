import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";

const { apiRequest, success, error, replace, router } = vi.hoisted(() => {
  const replace = vi.fn();
  return {
    apiRequest: vi.fn(),
    success: vi.fn(),
    error: vi.fn(),
    replace,
    router: { replace },
  };
});
vi.mock("@/lib/client/api", () => ({ apiRequest }));
vi.mock("next/navigation", () => ({ useRouter: () => router }));
vi.mock("@/shared/layout/site-header", () => ({
  SiteHeader: () => <header />,
}));
vi.mock("@/shared/ui/toast", () => ({ useToast: () => ({ success, error }) }));

import { AdminReviewsPage } from "./reviews-page";

const review = {
  id: "review-1",
  bookingId: "booking-1",
  reviewerAccountId: "customer-1",
  reviewerRole: "CUSTOMER",
  targetId: "provider-1",
  targetRole: "PROVIDER",
  rating: 4,
  comment: "Dịch vụ tốt",
  hidden: false,
  hiddenReason: null,
  createdAt: "2026-01-01T00:00:00Z",
};

describe("Admin review moderation", () => {
  beforeEach(() => {
    apiRequest.mockReset();
    success.mockReset();
    error.mockReset();
    replace.mockReset();
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { id: "admin-1", role: "ADMIN" };
      if (path === "admin/reviews?page=0&size=20") return [review];
      return review;
    });
  });

  it("loads reviews and requires a reason before hiding one", async () => {
    render(<AdminReviewsPage />);
    expect(await screen.findByText("Dịch vụ tốt")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Ẩn đánh giá" }));
    fireEvent.change(screen.getByRole("textbox", { name: "Lý do" }), {
      target: { value: "Nội dung vi phạm quy định" },
    });
    fireEvent.click(
      screen.getAllByRole("button", { name: /^Ẩn đánh giá$/ }).at(-1)!,
    );
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/reviews/review-1/moderation",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({
            hidden: true,
            reason: "Nội dung vi phạm quy định",
          }),
        }),
      ),
    );
  });

  it("searches reviews on the currently loaded page", async () => {
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { id: "admin-1", role: "ADMIN" };
      return [
        review,
        {
          ...review,
          id: "review-2",
          bookingId: "booking-2",
          comment: "Chất lượng rất tốt",
        },
      ];
    });

    render(<AdminReviewsPage />);
    const search = await screen.findByRole("searchbox", {
      name: "Tìm đánh giá trong trang này",
    });
    fireEvent.change(search, { target: { value: "chat luong" } });

    expect(screen.getByText("Chất lượng rất tốt")).toBeInTheDocument();
    expect(screen.queryByText("Dịch vụ tốt")).not.toBeInTheDocument();
  });

  it("keeps review cards compact and lets admins expand long comments", async () => {
    const longComment = "Nhận xét chi tiết về dịch vụ. ".repeat(10);
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { id: "admin-1", role: "ADMIN" };
      return [{ ...review, comment: longComment }];
    });

    render(<AdminReviewsPage />);

    const summary = await screen.findByText("Xem toàn bộ nhận xét");
    const card = summary.closest("article");
    expect(card).toHaveClass("min-h-[132px]");
    const details = summary.closest("details");
    if (!(details instanceof HTMLElement))
      throw new Error("Full review details were not rendered.");

    fireEvent.click(summary);

    expect(details).toHaveAttribute("open");
    expect(
      within(details).getByText((_, element) => element?.tagName === "P"),
    ).toHaveTextContent(longComment.trim());
  });

  it("shows a clear forbidden state when the reviews API returns 403", async () => {
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { id: "admin-1", role: "ADMIN" };
      throw Object.assign(new Error("Forbidden"), { status: 403 });
    });
    render(<AdminReviewsPage />);
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Bạn không có quyền xem danh sách đánh giá quản trị.",
    );
  });

  it("shows a hidden review again and sends the required reason", async () => {
    apiRequest.mockImplementation(
      async (path: string, options?: { method?: string; body?: string }) => {
        if (path === "me") return { id: "admin-1", role: "ADMIN" };
        if (path === "admin/reviews?page=0&size=20")
          return [
            { ...review, hidden: true, hiddenReason: "Đang xem xét lại" },
          ];
        if (
          path === "admin/reviews/review-1/moderation" &&
          options?.method === "PATCH"
        )
          return { ...review, hidden: false };
        return review;
      },
    );
    render(<AdminReviewsPage />);
    expect(await screen.findByText("Đang ẩn")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Hiện lại" }));
    fireEvent.change(screen.getByRole("textbox", { name: "Lý do" }), {
      target: { value: "Đã xác minh nội dung phù hợp" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Hiện đánh giá" }));
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/reviews/review-1/moderation",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({
            hidden: false,
            reason: "Đã xác minh nội dung phù hợp",
          }),
        }),
      ),
    );
  });

  it("redirects an expired session to login", async () => {
    apiRequest.mockRejectedValue(
      Object.assign(new Error("Unauthorized"), { status: 401 }),
    );
    render(<AdminReviewsPage />);
    await waitFor(() =>
      expect(replace).toHaveBeenCalledWith("/login?next=/admin/reviews"),
    );
  });
});
