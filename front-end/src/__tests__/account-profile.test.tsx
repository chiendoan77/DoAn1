import React from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  router: { replace: vi.fn() },
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("@/lib/api", () => ({
  apiRequest: mocks.apiRequest,
}));

vi.mock("next/navigation", () => ({
  useRouter: () => mocks.router,
}));

vi.mock("next/link", () => ({
  default: ({ children, href, ...props }: React.AnchorHTMLAttributes<HTMLAnchorElement> & { href: string }) => (
    <a href={href} {...props}>{children}</a>
  ),
}));

vi.mock("@/shared/components/site-header", () => ({
  SiteHeader: () => <header />,
}));

vi.mock("@/shared/ui/toast", () => ({
  useToast: () => ({ success: mocks.success, error: mocks.error }),
}));

import { AccountProfilePage } from "@/features/account/account-profile-page";

describe("customer account profile", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") {
        return {
          id: "customer-1",
          email: "customer@example.com",
          phoneNumber: "0900000000",
          username: "customer",
          fullName: "Lan",
          role: "CUSTOMER",
        };
      }
      if (path === "customer/profile") {
        return {
          displayName: "Lan",
          phoneNumber: "0900000000",
          defaultAddress: "Hà Nội",
        };
      }
      return {};
    });
  });

  it("loads the customer profile on its own page and saves changes", async () => {
    const user = userEvent.setup();
    render(<AccountProfilePage />);

    expect(await screen.findByRole("heading", { name: "Hồ sơ cá nhân" })).toBeInTheDocument();
    const displayName = await screen.findByRole("textbox", { name: "Tên hiển thị" });
    await user.clear(displayName);
    await user.type(displayName, "Lan Nguyễn");
    await user.click(screen.getByRole("button", { name: "Lưu hồ sơ" }));

    await waitFor(() => {
      expect(mocks.apiRequest).toHaveBeenCalledWith(
        "customer/profile",
        expect.objectContaining({
          method: "PUT",
          body: JSON.stringify({
            displayName: "Lan Nguyễn",
            phoneNumber: "0900000000",
            defaultAddress: "Hà Nội",
          }),
        }),
      );
    });
    expect(mocks.success).toHaveBeenCalledWith("Đã lưu hồ sơ khách hàng.");
  });

  it("shows a retryable error when the profile cannot be loaded", async () => {
    const user = userEvent.setup();
    mocks.apiRequest.mockRejectedValueOnce(new Error("Không thể tải hồ sơ."));

    render(<AccountProfilePage />);

    expect(await screen.findByRole("alert")).toHaveTextContent("Không thể tải hồ sơ.");
    await user.click(screen.getByRole("button", { name: "Thử lại" }));
    expect(await screen.findByRole("textbox", { name: "Tên hiển thị" })).toHaveValue("Lan");
  });
});
