import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  replace: vi.fn(),
}));

vi.mock("@/lib/client/api", () => ({ apiRequest: mocks.apiRequest }));
vi.mock("next/navigation", () => {
  const router = { replace: mocks.replace };
  return { useRouter: () => router };
});
vi.mock("@/shared/layout/site-header", () => ({
  SiteHeader: () => <header />,
}));
vi.mock("@/shared/ui/confirm-dialog", () => ({
  ConfirmDialog: ({
    open,
    title,
    confirmLabel,
    requireReason,
    onCancel,
    onConfirm,
  }: {
    open: boolean;
    title: string;
    confirmLabel: string;
    requireReason?: boolean;
    onCancel: () => void;
    onConfirm: (reason?: string) => void;
  }) =>
    open ? (
      <div role="dialog" aria-label={title}>
        {requireReason && (
          <textarea
            aria-label="Lý do"
            defaultValue="Không còn cung cấp dịch vụ."
          />
        )}
        <button
          onClick={() =>
            onConfirm(requireReason ? "Không còn cung cấp dịch vụ." : undefined)
          }
        >
          {confirmLabel}
        </button>
        <button onClick={onCancel}>Hủy</button>
      </div>
    ) : null,
}));

import { AdminCategoriesPage } from "@/features/admin/view/categories/categories-page";

const existingCategory = {
  id: "home-care",
  name: "Chăm sóc nhà cửa",
  description: "Dịch vụ chăm sóc nhà ở.",
  icon: "sparkles",
  displayOrder: 1,
  active: true,
};

describe("Admin category management", () => {
  let categoryStore: (typeof existingCategory)[];

  beforeEach(() => {
    vi.clearAllMocks();
    categoryStore = [existingCategory];
    mocks.apiRequest.mockImplementation(
      async (path: string, options?: { method?: string; body?: string }) => {
        if (path === "me") return { id: "admin-1", role: "ADMIN" };
        if (path === "admin/categories" && !options?.method)
          return categoryStore;
        if (path === "admin/categories" && options?.method === "POST") {
          const category = JSON.parse(options.body ?? "{}");
          categoryStore = [...categoryStore, { ...category, active: true }];
          return categoryStore[categoryStore.length - 1];
        }
        if (path.endsWith("/active") && options?.method === "PATCH") {
          const updated = {
            ...categoryStore[0],
            ...JSON.parse(options.body ?? "{}"),
          };
          categoryStore = [updated];
          return updated;
        }
        return undefined;
      },
    );
  });

  it("lists categories and creates a new one with dynamic metadata", async () => {
    render(<AdminCategoriesPage />);
    expect(await screen.findByText("Chăm sóc nhà cửa")).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText("Mã danh mục"), {
      target: { value: "home-repair" },
    });
    fireEvent.change(screen.getByLabelText("Tên danh mục"), {
      target: { value: "Sửa chữa nhà" },
    });
    fireEvent.change(screen.getByLabelText("Mô tả"), {
      target: { value: "Sửa chữa thiết bị gia đình." },
    });
    fireEvent.change(screen.getByRole("combobox", { name: "Icon" }), {
      target: { value: "wrench" },
    });
    fireEvent.change(screen.getByLabelText("Thứ tự hiển thị"), {
      target: { value: "2" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Tạo danh mục" }));

    await waitFor(() =>
      expect(mocks.apiRequest).toHaveBeenCalledWith(
        "admin/categories",
        expect.objectContaining({
          method: "POST",
          body: JSON.stringify({
            id: "home-repair",
            name: "Sửa chữa nhà",
            description: "Sửa chữa thiết bị gia đình.",
            icon: "wrench",
            displayOrder: 2,
          }),
        }),
      ),
    );
    expect(await screen.findByText("Sửa chữa nhà")).toBeInTheDocument();
  });

  it("searches the category list without requiring Vietnamese diacritics", async () => {
    categoryStore = [
      existingCategory,
      {
        ...existingCategory,
        id: "repair",
        name: "Sửa chữa",
        description: "Bảo trì thiết bị.",
      },
    ];
    render(<AdminCategoriesPage />);

    fireEvent.change(
      await screen.findByRole("searchbox", { name: "Tìm danh mục" }),
      {
        target: { value: "cham soc" },
      },
    );

    expect(
      screen.getByRole("heading", { name: "Chăm sóc nhà cửa" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "Sửa chữa" }),
    ).not.toBeInTheDocument();
  });

  it("shows a field error for an invalid category id without sending a request", async () => {
    render(<AdminCategoriesPage />);
    await screen.findByText("Chăm sóc nhà cửa");
    fireEvent.change(screen.getByLabelText("Mã danh mục"), {
      target: { value: "Bad ID" },
    });
    fireEvent.change(screen.getByLabelText("Tên danh mục"), {
      target: { value: "Danh mục sai" },
    });
    fireEvent.change(screen.getByLabelText("Mô tả"), {
      target: { value: "Mô tả" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Tạo danh mục" }));

    expect(
      await screen.findByText(/Mã danh mục gồm 3–40 ký tự thường/),
    ).toBeInTheDocument();
    expect(mocks.apiRequest).not.toHaveBeenCalledWith(
      "admin/categories",
      expect.objectContaining({ method: "POST" }),
    );
  });

  it("offers a selectbox with many supported icons instead of a text field", async () => {
    render(<AdminCategoriesPage />);
    await screen.findByText("Chăm sóc nhà cửa");

    const iconSelect = screen.getByRole("combobox", { name: "Icon" });
    expect(within(iconSelect).getAllByRole("option").length).toBeGreaterThan(
      10,
    );
    expect(
      within(iconSelect).getByRole("option", { name: "Điện lạnh" }),
    ).toHaveValue("snowflake");
    expect(
      within(iconSelect).getByRole("option", { name: "Thú cưng" }),
    ).toHaveValue("paw-print");
    expect(
      screen.queryByRole("textbox", { name: "Icon" }),
    ).not.toBeInTheDocument();
    expect(screen.queryByRole("radio")).not.toBeInTheDocument();
  });

  it("requires a reason and records the deactivation request", async () => {
    render(<AdminCategoriesPage />);
    await screen.findByText("Chăm sóc nhà cửa");
    fireEvent.click(screen.getByRole("button", { name: "Tắt" }));
    fireEvent.click(screen.getByRole("button", { name: "Tắt danh mục" }));

    await waitFor(() =>
      expect(mocks.apiRequest).toHaveBeenCalledWith(
        "admin/categories/home-care/active",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({
            active: false,
            reason: "Không còn cung cấp dịch vụ.",
          }),
        }),
      ),
    );
  });
});
