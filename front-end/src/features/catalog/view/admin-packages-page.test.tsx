import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import { AdminPackagesPage } from "@/features/catalog/view/admin-packages-page";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  success: vi.fn(),
}));

vi.mock("@/lib/api", () => ({ apiRequest: mocks.apiRequest }));
vi.mock("next/navigation", () => {
  const router = { replace: vi.fn() };
  return { useRouter: () => router };
});
vi.mock("@/shared/components/site-header", () => ({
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
