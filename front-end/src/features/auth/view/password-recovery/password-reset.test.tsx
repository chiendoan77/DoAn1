import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import React from "react";

const { apiRequest, getToken } = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  getToken: vi.fn(),
}));
vi.mock("@/lib/client/api", () => ({ apiRequest }));
vi.mock("next/navigation", () => ({
  useSearchParams: () => ({ get: getToken }),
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

import { ForgotPasswordForm } from "./forgot-password-form";
import { ResetPasswordForm } from "./reset-password-form";

describe("password reset flow", () => {
  beforeEach(() => {
    apiRequest
      .mockReset()
      .mockResolvedValue({ message: "Nếu tài khoản tồn tại" });
    getToken.mockReset();
  });

  it("requests a reset link by email and displays a generic response", async () => {
    render(<ForgotPasswordForm />);
    fireEvent.change(screen.getByLabelText("Email"), {
      target: { value: "person@example.com" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Gửi hướng dẫn" }));
    expect(await screen.findByRole("status")).toHaveTextContent(
      "Nếu tài khoản tồn tại",
    );
    expect(apiRequest).toHaveBeenCalledWith(
      "auth/forgot-password",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ identifier: "person@example.com" }),
      }),
    );
  });

  it("does not offer password submission without a token", () => {
    render(<ResetPasswordForm />);
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Liên kết đặt lại mật khẩu không có mã hợp lệ.",
    );
    expect(
      screen.queryByRole("button", { name: "Đặt lại mật khẩu" }),
    ).not.toBeInTheDocument();
    expect(apiRequest).not.toHaveBeenCalled();
  });

  it("submits the token from the email link and new password", async () => {
    getToken.mockReturnValue("one-time-token");
    render(<ResetPasswordForm />);
    fireEvent.change(screen.getByLabelText("Mật khẩu mới"), {
      target: { value: "NewPassword123" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Đặt lại mật khẩu" }));
    expect(await screen.findByRole("status")).toHaveTextContent(
      "Mật khẩu đã được cập nhật",
    );
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "auth/reset-password",
        expect.objectContaining({
          method: "POST",
          body: JSON.stringify({
            token: "one-time-token",
            newPassword: "NewPassword123",
          }),
        }),
      ),
    );
  });
});
