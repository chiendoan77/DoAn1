import React from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  router: { replace: vi.fn() },
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("@/lib/client/api", () => ({
  apiRequest: mocks.apiRequest,
  profileImageValidationError: (file: File | null) =>
    file && file.size > 5 * 1024 * 1024
      ? "Ảnh không được vượt quá 5 MB."
      : null,
  uploadProfileImage: (path: string, file: File) =>
    mocks.apiRequest(path, { method: "POST", body: file }),
}));

vi.mock("next/navigation", () => ({
  useRouter: () => mocks.router,
}));

vi.mock("next/link", () => ({
  default: ({
    children,
    href,
    ...props
  }: React.AnchorHTMLAttributes<HTMLAnchorElement> & { href: string }) => (
    <a href={href} {...props}>
      {children}
    </a>
  ),
}));

vi.mock("@/shared/layout/site-header", () => ({
  SiteHeader: () => <header />,
}));

vi.mock("@/shared/ui/toast", () => ({
  useToast: () => ({ success: mocks.success, error: mocks.error }),
}));

import { AccountProfilePage } from "@/features/account/view/account-profile-page";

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
          avatarUrl: null,
        };
      }
      if (path === "customer/profile/avatar") {
        return { imageUrl: "https://images.example.com/customer-avatar" };
      }
      return {};
    });
  });

  it("loads the customer profile on its own page and saves changes", async () => {
    const user = userEvent.setup();
    render(<AccountProfilePage />);

    expect(
      await screen.findByRole("heading", { name: "Hồ sơ cá nhân" }),
    ).toBeInTheDocument();
    const currentImagePanel = await screen.findByRole("complementary", {
      name: "Ảnh hồ sơ hiện tại",
    });
    const selectedImagePanel = await screen.findByRole("complementary", {
      name: "Ảnh đang chọn",
    });
    expect(
      await within(currentImagePanel).findByRole("img", {
        name: "Ảnh có sẵn: chưa có ảnh",
      }),
    ).toBeInTheDocument();
    expect(
      within(selectedImagePanel).getByRole("img", {
        name: "Ảnh đang chọn: chưa chọn ảnh",
      }),
    ).toBeInTheDocument();
    const form = screen.getByLabelText("Ảnh đại diện").closest("form");
    expect(form).not.toContainElement(
      within(currentImagePanel).getByRole("img", {
        name: "Ảnh có sẵn: chưa có ảnh",
      }),
    );
    expect(form).not.toContainElement(
      within(selectedImagePanel).getByRole("img", {
        name: "Ảnh đang chọn: chưa chọn ảnh",
      }),
    );
    const displayName = await screen.findByRole("textbox", {
      name: "Tên hiển thị",
    });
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
            avatarUrl: null,
          }),
        }),
      );
    });
    expect(mocks.success).toHaveBeenCalledWith("Đã lưu hồ sơ khách hàng.");
  });

  it("uploads a selected avatar before saving its URL to the customer profile", async () => {
    const user = userEvent.setup();
    render(<AccountProfilePage />);

    const file = new File(["image bytes"], "avatar.png", { type: "image/png" });
    await user.upload(await screen.findByLabelText("Ảnh đại diện"), file);
    await user.click(screen.getByRole("button", { name: "Lưu hồ sơ" }));

    await waitFor(() => {
      expect(mocks.apiRequest).toHaveBeenCalledWith("customer/profile/avatar", {
        method: "POST",
        body: file,
      });
      expect(mocks.apiRequest).toHaveBeenCalledWith(
        "customer/profile",
        expect.objectContaining({
          method: "PUT",
          body: expect.stringContaining(
            '"avatarUrl":"https://images.example.com/customer-avatar"',
          ),
        }),
      );
    });
  });

  it("shows a retryable error when the profile cannot be loaded", async () => {
    const user = userEvent.setup();
    mocks.apiRequest.mockRejectedValueOnce(new Error("Không thể tải hồ sơ."));

    render(<AccountProfilePage />);

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Không thể tải hồ sơ.",
    );
    await user.click(screen.getByRole("button", { name: "Thử lại" }));
    expect(
      await screen.findByRole("textbox", { name: "Tên hiển thị" }),
    ).toHaveValue("Lan");
  });
});
