import React from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { ApiRequestError } from "@/lib/client/api";
import { ProviderProfilePage } from "@/features/provider/view/profile/provider-profile-page";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  router: { replace: vi.fn(), back: vi.fn() },
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("@/lib/client/api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/client/api")>();
  return {
    ...actual,
    apiRequest: mocks.apiRequest,
    uploadProfileImage: (path: string, file: File) =>
      mocks.apiRequest(path, { method: "POST", body: file }),
  };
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
  useToast: () => ({ success: mocks.success, error: mocks.error }),
}));
vi.mock("@/shared/ui/confirm-dialog", () => ({
  ConfirmDialog: ({
    open,
    title,
    confirmLabel,
    loading,
    onConfirm,
    children,
  }: {
    open: boolean;
    title: string;
    confirmLabel: string;
    loading: boolean;
    onConfirm: () => void;
    children?: React.ReactNode;
  }) =>
    open ? (
      <div role="dialog" aria-label={title}>
        {children}
        <button disabled={loading} onClick={onConfirm}>
          {confirmLabel}
        </button>
      </div>
    ) : null,
}));

const account = {
  id: "provider-account",
  email: "provider@example.com",
  phoneNumber: "0901111222",
  username: "provider",
  fullName: "Tên tài khoản",
  role: "PROVIDER" as const,
};

const profile = {
  id: "provider-profile",
  fullName: "Tên hồ sơ hiện tại",
  phoneNumber: "0901234567",
  categoryIds: ["cleaning"],
  categories: [
    { id: "cleaning", status: "APPROVED" as const, rejectionReason: null },
  ],
  address: "Hà Nội",
  imageUrl: "https://example.com/provider.jpg",
  description: "Dịch vụ nhà ở",
  status: "APPROVED" as const,
  rating: 4.5,
  reviewCount: 2,
  demoData: false,
  rejectionReason: null,
};
const catalogCategories = [
  { id: "cleaning", name: "Dọn dẹp", description: "" },
  { id: "repair", name: "Sửa chữa", description: "" },
];

async function renderPage() {
  render(<ProviderProfilePage />);
  await screen.findByRole("heading", { name: "Hồ sơ nhà cung cấp" });
}

describe("provider profile management", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.apiRequest.mockImplementation(
      async (path: string, options?: { method?: string; body?: string }) => {
        if (path === "me") return account;
        if (path === "catalog/categories") return catalogCategories;
        if (path === "provider/profile/image")
          return { imageUrl: "https://images.example.com/new-provider.jpg" };
        if (path === "provider/profile" && options?.method === "PUT") {
          return {
            ...profile,
            ...JSON.parse(options.body ?? "{}"),
            status: "PENDING",
            rejectionReason: null,
          };
        }
        if (path === "provider/profile") return profile;
        return {};
      },
    );
  });

  it("shows the signed-in provider's current profile instead of redirecting to login", async () => {
    await renderPage();

    expect(
      await screen.findByDisplayValue("Tên hồ sơ hiện tại"),
    ).toBeInTheDocument();
    expect(screen.getByDisplayValue("0901234567")).toBeInTheDocument();
    expect(screen.getByLabelText("Ảnh đại diện / cơ sở")).toBeInTheDocument();
    expect(mocks.router.replace).not.toHaveBeenCalled();
  });

  it("shows the profile photo without redundant approval notices", async () => {
    await renderPage();

    const photo = await screen.findByRole("img", {
      name: "Ảnh hồ sơ nhà cung cấp",
    });
    const summary = screen.getByRole("complementary", {
      name: "Tên hồ sơ hiện tại",
    });
    expect(summary).toContainElement(photo);
    expect(screen.getByRole("img", { name: "Ảnh có sẵn" })).toHaveAttribute(
      "src",
      profile.imageUrl,
    );
    expect(
      screen.getByRole("img", { name: "Ảnh đang chọn: chưa chọn ảnh" }),
    ).toBeInTheDocument();
    expect(screen.queryByRole("status")).not.toBeInTheDocument();
    expect(
      screen.queryByText("Lưu ý khi cập nhật hồ sơ"),
    ).not.toBeInTheDocument();
  });

  it("shows rejection feedback in an accessible status notice", async () => {
    const rejectionReason = "Vui lòng bổ sung thông tin khu vực hoạt động.";
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return account;
      if (path === "catalog/categories") return catalogCategories;
      if (path === "provider/profile") {
        return { ...profile, status: "REJECTED", rejectionReason };
      }
      return {};
    });

    await renderPage();

    expect(await screen.findByRole("status")).toHaveTextContent(
      rejectionReason,
    );
  });

  it("uses the registered account phone when a legacy profile has no phone", async () => {
    mocks.apiRequest.mockImplementation(
      async (path: string, options?: { method?: string; body?: string }) => {
        if (path === "me") return account;
        if (path === "catalog/categories") return catalogCategories;
        if (path === "provider/profile" && options?.method === "PUT") {
          return {
            ...profile,
            ...JSON.parse(options.body ?? "{}"),
            status: "PENDING",
            rejectionReason: null,
          };
        }
        if (path === "provider/profile")
          return { ...profile, phoneNumber: null };
        return {};
      },
    );

    await renderPage();

    expect(await screen.findByLabelText(/Số điện thoại liên hệ/)).toHaveValue(
      account.phoneNumber,
    );
  });

  it("enforces the contact phone format and digit count in the browser", async () => {
    await renderPage();
    const phone = await screen.findByLabelText<HTMLInputElement>(
      /Số điện thoại liên hệ/,
    );
    for (const value of ["abc", "123", "1234567-", "0123456789012345", "1234/5678"]) {
      fireEvent.change(phone, { target: { value } });
      expect(phone.validity.patternMismatch, value).toBe(true);
    }
    for (const value of ["12345678", "+84 (90) 123-45.67", "123456789012345"]) {
      fireEvent.change(phone, { target: { value } });
      expect(phone.checkValidity(), value).toBe(true);
    }
  });

  it("saves name, phone, and image edits and reflects the pending approval state", async () => {
    await renderPage();
    fireEvent.change(await screen.findByLabelText(/Tên nhà cung cấp/), {
      target: { value: "Tên mới" },
    });
    fireEvent.change(await screen.findByLabelText(/Số điện thoại liên hệ/), {
      target: { value: "0987654321" },
    });
    const imageFile = new File(["image bytes"], "provider.jpg", {
      type: "image/jpeg",
    });
    fireEvent.change(await screen.findByLabelText("Ảnh đại diện / cơ sở"), {
      target: { files: [imageFile] },
    });

    expect(
      screen.getByRole("heading", { name: "Tên mới" }),
    ).toBeInTheDocument();

    const form = screen.getByLabelText(/Tên nhà cung cấp/).closest("form");
    expect(form).toBeValid();
    fireEvent.click(
      screen.getByRole("button", { name: "Lưu và gửi duyệt lại" }),
    );
    fireEvent.click(
      await screen.findByRole("button", { name: "Đồng ý cập nhật" }),
    );

    await waitFor(() =>
      expect(mocks.apiRequest).toHaveBeenCalledWith(
        "provider/profile",
        expect.objectContaining({
          method: "PUT",
          body: expect.stringContaining('"fullName":"Tên mới"'),
        }),
      ),
    );
    const updateCall = mocks.apiRequest.mock.calls.find(
      ([path, options]) =>
        path === "provider/profile" && options?.method === "PUT",
    );
    expect(JSON.parse(updateCall?.[1]?.body ?? "{}")).toMatchObject({
      fullName: "Tên mới",
      phoneNumber: "0987654321",
      imageUrl: "https://images.example.com/new-provider.jpg",
    });
    expect(mocks.apiRequest).toHaveBeenCalledWith("provider/profile/image", {
      method: "POST",
      body: imageFile,
    });
    expect(
      screen.getByRole("img", { name: "Ảnh hồ sơ nhà cung cấp" }),
    ).toHaveAttribute("src", "https://images.example.com/new-provider.jpg");
    expect(
      await screen.findByText("Hồ sơ đang chờ Admin duyệt"),
    ).toBeInTheDocument();
  });

  it("shows a failed image upload in the confirmation dialog and re-enables retry", async () => {
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return account;
      if (path === "catalog/categories") return catalogCategories;
      if (path === "provider/profile/image")
        throw new ApiRequestError("Không thể lưu ảnh hồ sơ.", 502);
      if (path === "provider/profile") return profile;
      return {};
    });

    await renderPage();
    const imageFile = new File(["image bytes"], "provider.jpg", {
      type: "image/jpeg",
    });
    fireEvent.change(await screen.findByLabelText("Ảnh đại diện / cơ sở"), {
      target: { files: [imageFile] },
    });
    fireEvent.click(
      screen.getByRole("button", { name: "Lưu và gửi duyệt lại" }),
    );
    const dialog = await screen.findByRole("dialog", {
      name: "Xác nhận cập nhật hồ sơ",
    });
    fireEvent.click(
      within(dialog).getByRole("button", { name: "Đồng ý cập nhật" }),
    );

    expect(await within(dialog).findByRole("alert")).toHaveTextContent(
      "Không thể lưu ảnh hồ sơ.",
    );
    expect(
      within(dialog).getByRole("button", { name: "Đồng ý cập nhật" }),
    ).toBeEnabled();
    expect(mocks.apiRequest).not.toHaveBeenCalledWith(
      "provider/profile",
      expect.objectContaining({ method: "PUT" }),
    );
  });

  it("treats a missing profile as an application form, not a login failure", async () => {
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return account;
      if (path === "catalog/categories") return catalogCategories;
      if (path === "provider/profile")
        throw new ApiRequestError("Chưa có hồ sơ.", 404);
      return {};
    });

    await renderPage();

    expect(
      await screen.findByRole("heading", { name: "Tạo hồ sơ nhà cung cấp" }),
    ).toBeInTheDocument();
    expect(await screen.findByLabelText(/Tên nhà cung cấp/)).toHaveValue(
      account.fullName,
    );
    expect(await screen.findByLabelText(/Số điện thoại liên hệ/)).toHaveValue(
      account.phoneNumber,
    );
    expect(mocks.router.replace).not.toHaveBeenCalled();
  });

  it("registers another category without changing the existing approved category", async () => {
    const updatedProfile = {
      ...profile,
      categoryIds: ["cleaning", "repair"],
      categories: [
        ...profile.categories,
        { id: "repair", status: "PENDING" as const, rejectionReason: null },
      ],
    };
    mocks.apiRequest.mockImplementation(
      async (path: string, options?: { method?: string; body?: string }) => {
        if (path === "me") return account;
        if (path === "catalog/categories") return catalogCategories;
        if (
          path === "provider/profile/categories" &&
          options?.method === "POST"
        )
          return updatedProfile;
        if (path === "provider/profile") return profile;
        return {};
      },
    );

    await renderPage();
    const registerButton = screen.getByRole("button", { name: "Đăng ký thêm" });
    expect(registerButton).toBeEnabled();
    fireEvent.click(registerButton);
    expect(
      await screen.findByText(/chọn ít nhất một danh mục để đăng ký/i),
    ).toBeInTheDocument();
    fireEvent.click(screen.getByLabelText("Sửa chữa"));
    fireEvent.click(screen.getByRole("button", { name: "Đăng ký thêm" }));

    await waitFor(() =>
      expect(mocks.apiRequest).toHaveBeenCalledWith(
        "provider/profile/categories",
        expect.objectContaining({
          method: "POST",
          body: JSON.stringify({ categoryIds: ["repair"] }),
        }),
      ),
    );
    expect(await screen.findByText("Chờ duyệt")).toBeInTheDocument();
    expect(screen.getAllByText("Đã duyệt").length).toBeGreaterThan(0);
  });

  it("withdraws a pending category request", async () => {
    const profileWithPending = {
      ...profile,
      categoryIds: ["cleaning", "repair"],
      categories: [
        ...profile.categories,
        { id: "repair", status: "PENDING" as const, rejectionReason: null },
      ],
    };
    let currentProfile = profileWithPending;
    mocks.apiRequest.mockImplementation(
      async (path: string, options?: { method?: string }) => {
        if (path === "me") return account;
        if (path === "catalog/categories") return catalogCategories;
        if (
          path === "provider/profile/categories/repair" &&
          options?.method === "DELETE"
        ) {
          currentProfile = profile;
          return undefined;
        }
        if (path === "provider/profile") return currentProfile;
        return {};
      },
    );

    await renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Rút yêu cầu" }));
    await waitFor(() =>
      expect(mocks.apiRequest).toHaveBeenCalledWith(
        "provider/profile/categories/repair",
        { method: "DELETE" },
      ),
    );
    expect((await screen.findAllByText("Đã duyệt")).length).toBeGreaterThan(0);
    expect(
      screen.queryByRole("button", { name: "Rút yêu cầu" }),
    ).not.toBeInTheDocument();
  });
});
