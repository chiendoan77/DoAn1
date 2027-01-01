import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";

const { apiRequest, success } = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  success: vi.fn(),
}));
vi.mock("@/lib/client/api", () => ({ apiRequest }));
vi.mock("next/navigation", () => {
  const router = { replace: vi.fn() };
  return { useRouter: () => router };
});
vi.mock("@/shared/layout/site-header", () => ({
  SiteHeader: () => <header />,
}));
vi.mock("@/shared/ui/toast", () => ({ useToast: () => ({ success }) }));

import { AdminAccountsPage } from "./accounts-page";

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
});
