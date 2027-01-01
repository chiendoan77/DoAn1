import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import { AdminPackagesPage } from "@/features/catalog/view/admin-packages/admin-packages-page";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  success: vi.fn(),
}));

vi.mock("@/lib/client/api", () => ({ apiRequest: mocks.apiRequest }));
vi.mock("next/navigation", () => {
  const router = { replace: vi.fn() };
  return { useRouter: () => router };
});
vi.mock("@/shared/layout/site-header", () => ({
  SiteHeader: () => <header />,
}));
vi.mock("@/shared/ui/confirm-dialog", () => ({ ConfirmDialog: () => null }));
vi.mock("@/shared/ui/toast", () => ({
  useToast: () => ({ success: mocks.success }),
}));

describe("Admin package management", () => {
  beforeEach(() => {
    mocks.apiRequest.mockReset();
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "ADMIN" };
      if (path === "admin/packages/pending?page=0&size=100") {
        return {
          content: [
            {
              id: "package-1",
              name: "Gói dọn nhà",
              description: "Vệ sinh nhà ở",
              price: 100000,
              durationMinutes: 60,
              providerPhone: "0900000000",
              status: "PENDING_APPROVAL",
              version: 1,
            },
            {
              id: "package-2",
              name: "Gói sửa điện",
              description: "Sửa thiết bị điện",
              price: 200000,
              durationMinutes: 90,
              providerPhone: "0900000001",
              status: "PENDING_APPROVAL",
              version: 1,
            },
          ],
          totalElements: 2,
          totalPages: 1,
          number: 0,
          size: 100,
        };
      }
      return undefined;
    });
  });

  it("can inspect deleted package history by ID without exposing a moderation action", async () => {
    const id = "aabbccdd-1111-4111-8111-aaaaaaaaaaaa";
    const base = mocks.apiRequest.getMockImplementation()!;
    mocks.apiRequest.mockImplementation(async (path: string) =>
      path === `admin/packages/${id}/history`
        ? [{ id: "history-1", packageId: id, actorId: "provider-account-1", action: "DELETED",
            adminId: null, packageVersion: 4, createdAt: "2026-01-02T12:00:00Z" }]
        : base(path),
    );
    render(<AdminPackagesPage />);
    await screen.findByRole("heading", { name: "Gói sửa điện" });
    const search = screen.getByRole("searchbox");
    fireEvent.change(search, { target: { value: "../history" } });
    expect(screen.queryByRole("button", { name: "Tra lịch sử theo mã" })).not.toBeInTheDocument();
    fireEvent.change(search, { target: { value: id } });
    fireEvent.click(screen.getByRole("button", { name: "Tra lịch sử theo mã" }));
    expect(await screen.findByText("Đã xóa khỏi danh sách")).toBeInTheDocument();
    expect(screen.getByText(/provider-account-1/)).toBeInTheDocument();
    expect(screen.getByText(/Phiên bản 4/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Duyệt" })).not.toBeInTheDocument();
    fireEvent.change(search, { target: { value: "" } });
    expect(screen.queryByText(/provider-account-1/)).not.toBeInTheDocument();
  });

  it("filters packages by text on the current list", async () => {
    render(<AdminPackagesPage />);

    await screen.findByRole("heading", { name: "Gói sửa điện" });
    fireEvent.change(
      screen.getByRole("searchbox", {
        name: "Tìm gói dịch vụ trong danh sách",
      }),
      {
        target: { value: "don nha" },
      },
    );

    expect(
      screen.getByRole("heading", { name: "Gói dọn nhà" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "Gói sửa điện" }),
    ).not.toBeInTheDocument();
  });
});
