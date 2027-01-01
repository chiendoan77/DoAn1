import React from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { ProviderPackagesPage } from "@/features/catalog/view/provider-packages/provider-packages-page";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  router: { replace: vi.fn() },
}));

const providerProfile = {
  id: "provider-profile",
  fullName: "Nhà cung cấp",
  phoneNumber: "0901234567",
  categoryIds: ["cleaning"],
  categories: [{ id: "cleaning", status: "APPROVED", rejectionReason: null }],
  address: "Hà Nội",
  imageUrl: "https://example.com/provider.jpg",
  description: "Dịch vụ nhà ở",
  status: "APPROVED",
  rating: 0,
  reviewCount: 0,
  demoData: false,
  rejectionReason: null,
};

const existingPackage = {
  id: "package-1",
  providerId: "provider-profile",
  categoryId: "cleaning",
  name: "Dọn nhà cơ bản",
  description: "Vệ sinh căn hộ",
  price: 250000,
  durationMinutes: 90,
  providerPhone: providerProfile.phoneNumber,
  status: "APPROVED",
  rejectionReason: null,
  version: 3,
  createdAt: "2026-01-01T00:00:00Z",
  updatedAt: "2026-01-01T00:00:00Z",
};

vi.mock("@/lib/client/api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/client/api")>();
  return { ...actual, apiRequest: mocks.apiRequest };
});
vi.mock("next/navigation", () => ({ useRouter: () => mocks.router }));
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
  useToast: () => ({ success: vi.fn(), error: vi.fn() }),
}));

async function renderPage() {
  render(<ProviderPackagesPage />);
  await screen.findByRole("heading", { name: "Gói dịch vụ của tôi" });
}

describe("provider package creation validation", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "PROVIDER", phoneNumber: "0901111222" };
      if (path === "catalog/categories")
        return [{ id: "cleaning", name: "Dọn dẹp" }];
      if (path === "provider/packages/my?page=0&size=100")
        return { content: [] };
      if (path === "provider/profile") return providerProfile;
      return {};
    });
  });

  it("submits the displayed default when typing overlaps the initial load", async () => {
    const base = mocks.apiRequest.getMockImplementation()!;
    let finishLoading!: () => void;
    const pending = new Promise<void>((resolve) => { finishLoading = resolve; });
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path.startsWith("provider/packages/my?")) await pending;
      return base(path);
    });
    await renderPage();
    const create = screen.getByRole("button", { name: "Tạo bản nháp" });
    const name = screen.getByLabelText("Tên gói");
    expect(create).toBeDisabled();
    fireEvent.change(name, { target: { value: "Dọn" } });
    await act(async () => {
      finishLoading();
      // Let the load queue its update before the next keystroke is committed.
      await new Promise((resolve) => setTimeout(resolve, 0));
      fireEvent.change(name, { target: { value: "Dọn nhà" } });
    });
    const category = screen.getByRole("combobox", { name: "Danh mục" });
    expect(category).toHaveValue("cleaning");
    expect(create).toBeEnabled();
    fireEvent.change(screen.getByLabelText("Giá cố định (VND)"), { target: { value: "250000" } });
    fireEvent.change(screen.getByLabelText("Thời lượng (phút)"), { target: { value: "60" } });
    fireEvent.change(screen.getByLabelText("Mô tả"), { target: { value: "Vệ sinh nhà" } });
    fireEvent.click(create);
    await waitFor(() => expect(mocks.apiRequest).toHaveBeenCalledWith(
      "provider/packages",
      expect.objectContaining({ method: "POST" }),
    ));
    const [, options] = mocks.apiRequest.mock.calls.find(([path]) => path === "provider/packages")!;
    expect(JSON.parse(options.body)).toMatchObject({ name: "Dọn nhà", categoryId: "cleaning" });
  });

  it("defaults to an approved category and preserves an explicit change", async () => {
    const base = mocks.apiRequest.getMockImplementation()!;
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "catalog/categories") return [
        { id: "pending", name: "Chờ duyệt" },
        { id: "repair", name: "Sửa chữa" },
        { id: "cleaning", name: "Dọn dẹp" },
      ];
      if (path === "provider/profile") return {
        ...providerProfile,
        categoryIds: ["pending", "repair", "cleaning"],
        categories: [
          { id: "pending", status: "PENDING" },
          { id: "repair", status: "APPROVED" },
          ...providerProfile.categories,
        ],
      };
      return base(path);
    });
    await renderPage();
    await screen.findByRole("option", { name: "Sửa chữa" });
    const category = screen.getByRole("combobox", { name: "Danh mục" });
    expect(category).toHaveValue("repair");
    expect(screen.queryByRole("option", { name: "Chờ duyệt" })).toBeNull();
    fireEvent.change(category, { target: { value: "cleaning" } });
    fireEvent.change(screen.getByLabelText("Tên gói"), { target: { value: "Dọn nhà" } });
    fireEvent.submit(category.closest("form")!);
    expect(mocks.apiRequest).toHaveBeenCalledWith(
      "provider/packages",
      expect.objectContaining({ body: expect.stringContaining('"categoryId":"cleaning"') }),
    );
    await waitFor(() => expect(category).toHaveValue("repair"));
  });

  it("blocks submission when the profile has no eligible category", async () => {
    const base = mocks.apiRequest.getMockImplementation()!;
    mocks.apiRequest.mockImplementation(async (path: string) =>
      path === "provider/profile" ? { ...providerProfile, categories: [], categoryIds: [] } : base(path),
    );
    await renderPage();
    await screen.findByText("Bạn chưa tạo gói dịch vụ nào.");
    const create = screen.getByRole("button", { name: "Tạo bản nháp" });
    expect(create).toBeDisabled();
    fireEvent.submit(create.closest("form")!);
    expect(mocks.apiRequest).not.toHaveBeenCalledWith("provider/packages", expect.anything());
  });

  it("requires an explicit replacement when the edited category is unavailable", async () => {
    const base = mocks.apiRequest.getMockImplementation()!;
    mocks.apiRequest.mockImplementation(async (path: string) =>
      path.startsWith("provider/packages/my?")
        ? { content: [{ ...existingPackage, categoryId: "retired" }] }
        : base(path),
    );
    await renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Chỉnh sửa" }));
    const category = screen.getByRole("combobox", { name: "Danh mục" });
    expect(category).toHaveValue("");
    const save = screen.getByRole("button", { name: "Lưu thay đổi" });
    expect(save).toBeDisabled();
    fireEvent.submit(save.closest("form")!);
    expect(mocks.apiRequest).not.toHaveBeenCalledWith("provider/packages/package-1", expect.anything());
    fireEvent.change(category, { target: { value: "cleaning" } });
    expect(save).toBeEnabled();
    fireEvent.click(save);
    await waitFor(() => expect(mocks.apiRequest).toHaveBeenCalledWith(
      "provider/packages/package-1",
      expect.objectContaining({ method: "PUT", body: expect.stringContaining('"categoryId":"cleaning"') }),
    ));
  });

  it.each(["DRAFT", "REJECTED"])("archives %s with the displayed version and clears its editor", async (status) => {
    const base = mocks.apiRequest.getMockImplementation()!;
    let removed = false;
    mocks.apiRequest.mockImplementation(async (path: string, options?: RequestInit) => {
      if (path.startsWith("provider/packages/my?")) {
        return { content: removed ? [] : [{ ...existingPackage, status }] };
      }
      if (options?.method === "DELETE") {
        removed = true;
        return;
      }
      return base(path);
    });
    await renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Chỉnh sửa" }));
    expect(Boolean(screen.queryByRole("button", { name: "Gửi duyệt" }))).toBe(status === "DRAFT");
    fireEvent.click(screen.getByRole("button", { name: "Lưu trữ" }));
    const dialog = within(screen.getByRole("dialog"));
    const confirm = dialog.getByRole("button", { name: "Lưu trữ" });
    expect(confirm).toBeDisabled();
    fireEvent.change(dialog.getByRole("textbox"), { target: { value: existingPackage.name } });
    fireEvent.click(confirm);
    expect(await screen.findByText("Bạn chưa tạo gói dịch vụ nào.")).toBeInTheDocument();
    expect(mocks.apiRequest).toHaveBeenCalledWith(
      "provider/packages/package-1?expectedVersion=3", { method: "DELETE" },
    );
    expect(screen.getByLabelText("Tên gói")).toHaveValue("");
  });

  it.each(["APPROVED", "PENDING_APPROVAL", "INACTIVE"])("does not offer deletion for %s", async (status) => {
    const base = mocks.apiRequest.getMockImplementation()!;
    mocks.apiRequest.mockImplementation(async (path: string) =>
      path.startsWith("provider/packages/my?") ? { content: [{ ...existingPackage, status }] } : base(path),
    );
    await renderPage();
    await screen.findByRole("heading", { name: existingPackage.name });
    expect(screen.queryByRole("button", { name: /Lưu trữ|Ngừng hoạt động/ })).not.toBeInTheDocument();
  });

  it("keeps the package visible when the version is stale", async () => {
    const base = mocks.apiRequest.getMockImplementation()!;
    mocks.apiRequest.mockImplementation(async (path: string, options?: RequestInit) => {
      if (path.startsWith("provider/packages/my?")) {
        return { content: [{ ...existingPackage, status: "DRAFT" }] };
      }
      if (options?.method === "DELETE") throw new Error("Phiên bản đã thay đổi.");
      return base(path);
    });
    await renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Lưu trữ" }));
    const dialog = within(screen.getByRole("dialog"));
    fireEvent.change(dialog.getByRole("textbox"), { target: { value: existingPackage.name } });
    fireEvent.click(dialog.getByRole("button", { name: "Lưu trữ" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Phiên bản đã thay đổi.");
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(screen.getByRole("heading", { name: existingPackage.name })).toBeInTheDocument();
  });

  it("uses the provider's profile phone as a read-only package value", async () => {
    await renderPage();
    const phone = (await screen.findByRole("textbox", {
      name: /Số điện thoại hiển thị trên gói/,
    })) as HTMLInputElement;

    expect(phone).toHaveValue(providerProfile.phoneNumber);
    expect(phone).toHaveAttribute("readonly");

    fireEvent.change(screen.getByLabelText("Tên gói"), {
      target: { value: "Gói vệ sinh" },
    });
    fireEvent.change(screen.getByLabelText("Giá cố định (VND)"), {
      target: { value: "150000" },
    });
    fireEvent.change(screen.getByLabelText("Thời lượng (phút)"), {
      target: { value: "60" },
    });
    fireEvent.change(screen.getByLabelText("Mô tả"), {
      target: { value: "Vệ sinh nhà ở" },
    });
    const form = screen
      .getByRole("button", { name: "Tạo bản nháp" })
      .closest("form");
    fireEvent.submit(form!);

    await waitFor(() =>
      expect(mocks.apiRequest).toHaveBeenCalledWith(
        "provider/packages",
        expect.objectContaining({
          method: "POST",
          body: expect.stringContaining(
            `"providerPhone":"${providerProfile.phoneNumber}"`,
          ),
        }),
      ),
    );
  });

  it("places package entry beside the package list and opens the selected package for editing", async () => {
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me")
        return { role: "PROVIDER", phoneNumber: providerProfile.phoneNumber };
      if (path === "catalog/categories")
        return [{ id: "cleaning", name: "Dọn dẹp" }];
      if (path === "provider/packages/my?page=0&size=100")
        return { content: [existingPackage] };
      if (path === "provider/profile") return providerProfile;
      return {};
    });

    await renderPage();

    const formSection = screen
      .getByRole("heading", { name: "Tạo gói mới" })
      .closest("section");
    const listSection = screen
      .getByRole("heading", { name: "Danh sách gói" })
      .closest("section");
    expect(formSection?.parentElement).toBe(listSection?.parentElement);

    fireEvent.click(screen.getByRole("button", { name: "Chỉnh sửa" }));

    expect(
      screen.getByRole("heading", { name: "Cập nhật gói" }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText("Tên gói")).toHaveValue(existingPackage.name);
    expect(screen.getByLabelText("Giá cố định (VND)")).toHaveValue(
      existingPackage.price,
    );
    expect(screen.getByLabelText("Thời lượng (phút)")).toHaveValue(
      existingPackage.durationMinutes,
    );
    expect(screen.getByLabelText("Mô tả")).toHaveValue(
      existingPackage.description,
    );
  });

  it("uses the registered account phone when a legacy profile has no phone", async () => {
    const accountPhone = "0901111222";
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "PROVIDER", phoneNumber: accountPhone };
      if (path === "catalog/categories")
        return [{ id: "cleaning", name: "Dọn dẹp" }];
      if (path === "provider/packages/my?page=0&size=100")
        return { content: [] };
      if (path === "provider/profile")
        return { ...providerProfile, phoneNumber: null };
      return {};
    });

    await renderPage();
    const phone = (await screen.findByRole("textbox", {
      name: /Số điện thoại hiển thị trên gói/,
    })) as HTMLInputElement;

    expect(phone).toHaveValue(accountPhone);
    expect(phone).toHaveAttribute("readonly");

    fireEvent.change(screen.getByLabelText("Tên gói"), {
      target: { value: "Gói vệ sinh" },
    });
    fireEvent.change(screen.getByLabelText("Giá cố định (VND)"), {
      target: { value: "150000" },
    });
    fireEvent.change(screen.getByLabelText("Thời lượng (phút)"), {
      target: { value: "60" },
    });
    fireEvent.change(screen.getByLabelText("Mô tả"), {
      target: { value: "Vệ sinh nhà ở" },
    });
    const form = screen
      .getByRole("button", { name: "Tạo bản nháp" })
      .closest("form");
    fireEvent.submit(form!);

    await waitFor(() =>
      expect(mocks.apiRequest).toHaveBeenCalledWith(
        "provider/packages",
        expect.objectContaining({
          method: "POST",
          body: expect.stringContaining(`"providerPhone":"${accountPhone}"`),
        }),
      ),
    );
  });

  it("prevents package creation when neither profile nor account has a phone number", async () => {
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "PROVIDER", phoneNumber: "" };
      if (path === "catalog/categories")
        return [{ id: "cleaning", name: "Dọn dẹp" }];
      if (path === "provider/packages/my?page=0&size=100")
        return { content: [] };
      if (path === "provider/profile")
        return { ...providerProfile, phoneNumber: null };
      return {};
    });

    await renderPage();

    expect(
      await screen.findByRole("textbox", {
        name: /Số điện thoại hiển thị trên gói/,
      }),
    ).toHaveValue("");
    expect(screen.getByRole("button", { name: "Tạo bản nháp" })).toBeDisabled();
  });

  it("rejects durations above the Catalog maximum", async () => {
    await renderPage();
    const duration = screen.getByRole("spinbutton", {
      name: "Thời lượng (phút)",
    }) as HTMLInputElement;

    duration.value = "1441";
    expect(duration.checkValidity()).toBe(false);

    duration.value = "1440";
    expect(duration.checkValidity()).toBe(true);
  });

  it("rejects prices above the Catalog integer precision", async () => {
    await renderPage();
    const price = screen.getByRole("spinbutton", {
      name: "Giá cố định (VND)",
    }) as HTMLInputElement;

    price.value = "10000000000";
    expect(price.checkValidity()).toBe(false);

    price.value = "9999999999";
    expect(price.checkValidity()).toBe(true);
  });
});
