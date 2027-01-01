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
vi.mock("@/lib/client/api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/client/api")>();
  return {
    ...actual,
    apiRequest,
    uploadProfileImage: (path: string, file: File) =>
      apiRequest(path, { method: "POST", body: file }),
  };
});
vi.mock("next/navigation", () => ({ useRouter: () => router }));
vi.mock("@/shared/layout/site-header", () => ({
  SiteHeader: () => <header />,
}));
vi.mock("@/shared/ui/toast", () => ({ useToast: () => ({ success, error }) }));

import { AdminProvidersPage } from "./providers-page";

const provider = {
  id: "provider-1",
  fullName: "Trần Bình",
  categoryIds: ["cleaning"],
  categories: [{ id: "cleaning", name: "Dọn dẹp nhà", description: "" }],
  address: "Hà Nội",
  imageUrl: "https://example.com/provider.jpg",
  description: "Dịch vụ vệ sinh",
  status: "APPROVED",
  suspended: false,
  rating: 4.5,
  reviewCount: 3,
  demoData: false,
};
const account = {
  id: "provider-account-1",
  email: "provider@example.com",
  phoneNumber: "0900000000",
  username: "provider",
  fullName: "Trần Bình",
  role: "PROVIDER",
  status: "ACTIVE",
  createdAt: "2026-01-01T00:00:00Z",
};

function setupApi() {
  apiRequest.mockImplementation(
    async (path: string, options?: { method?: string }) => {
      if (path === "me") return { id: "admin-1", role: "ADMIN" };
      if (path === "admin/providers/pending") return [];
      if (path === "admin/providers?page=0&size=20")
        return {
          content: [provider],
          totalElements: 1,
          totalPages: 1,
          size: 20,
          number: 0,
        };
      if (path === "admin/users?page=0&size=100")
        return {
          content: [account],
          totalElements: 1,
          totalPages: 1,
          size: 100,
          number: 0,
        };
      if (path === "catalog/categories")
        return [{ id: "cleaning", name: "Dọn dẹp nhà", description: "" }];
      if (path.endsWith("/image") && options?.method === "POST") {
        return { imageUrl: "https://images.example.com/provider" };
      }
      if (
        path === "admin/providers/provider-1/suspension" &&
        options?.method === "PATCH"
      )
        return undefined;
      if (path === "admin/providers" && options?.method === "POST")
        return provider;
      return undefined;
    },
  );
}

describe("Admin provider management", () => {
  beforeEach(() => {
    apiRequest.mockReset();
    success.mockReset();
    error.mockReset();
    replace.mockReset();
    setupApi();
  });

  it("loads all provider states and confirms suspension before calling the API", async () => {
    render(<AdminProvidersPage />);
    fireEvent.change(
      await screen.findByRole("searchbox", {
        name: "Tìm hồ sơ trên trang này",
      }),
      {
        target: { value: "ha noi" },
      },
    );
    expect(await screen.findByText("Trần Bình")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Tạm khóa" }));
    expect(await screen.findByText("Tạm khóa Trần Bình?")).toBeInTheDocument();
    fireEvent.click(
      screen.getByRole("button", { name: "Tạm khóa nhà cung cấp" }),
    );
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/providers/provider-1/suspension",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({ suspended: true }),
        }),
      ),
    );
    expect(success).toHaveBeenCalledWith("Đã tạm khóa nhà cung cấp.");
    expect(await screen.findByText(/Đang tạm khóa/)).toBeInTheDocument();
    fireEvent.click(await screen.findByRole("button", { name: "Mở khóa" }));
    fireEvent.click(
      await screen.findByRole("button", { name: "Mở khóa nhà cung cấp" }),
    );
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/providers/provider-1/suspension",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({ suspended: false }),
        }),
      ),
    );
  });

  it("filters the pending provider queue", async () => {
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { id: "admin-1", role: "ADMIN" };
      if (path === "admin/providers/pending") return [provider];
      if (path === "admin/providers?page=0&size=20")
        return {
          content: [],
          totalElements: 0,
          totalPages: 0,
          size: 20,
          number: 0,
        };
      if (path === "admin/users?page=0&size=100")
        return {
          content: [],
          totalElements: 0,
          totalPages: 0,
          size: 100,
          number: 0,
        };
      if (path === "catalog/categories")
        return [{ id: "cleaning", name: "Dọn dẹp nhà", description: "" }];
      return undefined;
    });

    render(<AdminProvidersPage />);
    fireEvent.change(
      await screen.findByRole("searchbox", { name: "Tìm hồ sơ chờ duyệt" }),
      {
        target: { value: "ve sinh" },
      },
    );

    expect(screen.getByText("Dịch vụ vệ sinh")).toBeInTheDocument();
    fireEvent.change(
      screen.getByRole("searchbox", { name: "Tìm hồ sơ chờ duyệt" }),
      {
        target: { value: "khong co" },
      },
    );
    expect(
      screen.getByText("Không tìm thấy hồ sơ phù hợp"),
    ).toBeInTheDocument();
  });

  it("validates each required DTO field before submitting", async () => {
    render(<AdminProvidersPage />);
    await screen.findByRole("heading", { name: "Tạo hồ sơ nhà cung cấp" });
    expect(
      screen.getByRole("img", { name: "Ảnh có sẵn: chưa có ảnh" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("img", { name: "Ảnh đang chọn: chưa chọn ảnh" }),
    ).toBeInTheDocument();
    const form = screen
      .getByRole("button", { name: "Tạo hồ sơ" })
      .closest("form");
    fireEvent.submit(form!);
    expect(
      await screen.findByText("Hãy chọn tài khoản nhà cung cấp."),
    ).toBeInTheDocument();
    expect(
      screen.getByText("Tên nhà cung cấp không được để trống."),
    ).toBeInTheDocument();
    expect(screen.getByText("Chọn ít nhất một danh mục.")).toBeInTheDocument();
    expect(
      screen.getByText("Địa chỉ không được để trống."),
    ).toBeInTheDocument();
    expect(
      screen.getByText("Hãy chọn ảnh hồ sơ nhà cung cấp."),
    ).toBeInTheDocument();
    expect(screen.getByText("Mô tả không được để trống.")).toBeInTheDocument();
    expect(apiRequest).not.toHaveBeenCalledWith(
      "admin/providers",
      expect.anything(),
    );
  });

  it("maps backend validation errors to the matching provider field", async () => {
    apiRequest.mockImplementation(
      async (path: string, options?: { method?: string }) => {
        if (path === "me") return { id: "admin-1", role: "ADMIN" };
        if (path === "admin/providers/pending") return [];
        if (path === "admin/providers?page=0&size=20")
          return {
            content: [],
            totalElements: 0,
            totalPages: 0,
            size: 20,
            number: 0,
          };
        if (path === "admin/users?page=0&size=100")
          return {
            content: [account],
            totalElements: 1,
            totalPages: 1,
            size: 100,
            number: 0,
          };
        if (path === "catalog/categories")
          return [{ id: "cleaning", name: "Dọn dẹp nhà", description: "" }];
        if (path.endsWith("/image") && options?.method === "POST") {
          return { imageUrl: "https://images.example.com/provider" };
        }
        if (path === "admin/providers" && options?.method === "POST") {
          throw Object.assign(new Error("Tên đã tồn tại"), {
            status: 400,
            fieldErrors: { fullName: "Tên nhà cung cấp không hợp lệ." },
          });
        }
        return undefined;
      },
    );
    render(<AdminProvidersPage />);
    await screen.findByRole("heading", { name: "Tạo hồ sơ nhà cung cấp" });
    fireEvent.change(screen.getByLabelText("Tài khoản nhà cung cấp"), {
      target: { value: account.id },
    });
    fireEvent.change(screen.getByLabelText("Tên hiển thị"), {
      target: { value: "Trần Bình" },
    });
    fireEvent.change(screen.getByLabelText("Địa chỉ"), {
      target: { value: "Hà Nội" },
    });
    const imageFile = new File(["image bytes"], "provider.jpg", {
      type: "image/jpeg",
    });
    fireEvent.change(screen.getByLabelText("Ảnh đại diện / cơ sở"), {
      target: { files: [imageFile] },
    });
    fireEvent.change(screen.getByLabelText("Mô tả"), {
      target: { value: "Dịch vụ sửa chữa" },
    });
    fireEvent.click(screen.getByLabelText("Dọn dẹp nhà"));
    fireEvent.click(screen.getByRole("button", { name: "Tạo hồ sơ" }));
    expect(
      await screen.findByText("Tên nhà cung cấp không hợp lệ."),
    ).toBeInTheDocument();
    const createCall = apiRequest.mock.calls.find(
      ([path, options]) =>
        path === "admin/providers" && options?.method === "POST",
    );
    expect(JSON.parse(createCall?.[1]?.body ?? "{}")).toMatchObject({
      identityAccountId: account.id,
      fullName: "Trần Bình",
      categoryIds: ["cleaning"],
      address: "Hà Nội",
      imageUrl: "https://images.example.com/provider",
      description: "Dịch vụ sửa chữa",
    });
    expect(apiRequest).toHaveBeenCalledWith(
      `admin/providers/${account.id}/image`,
      { method: "POST", body: imageFile },
    );
  });

  it("redirects an expired Admin session to login", async () => {
    apiRequest.mockRejectedValue(
      Object.assign(new Error("Unauthorized"), { status: 401 }),
    );
    render(<AdminProvidersPage />);
    await waitFor(() =>
      expect(replace).toHaveBeenCalledWith("/login?next=/admin/providers"),
    );
  });

  it("loads the default pending category-request queue and approves a request", async () => {
    apiRequest.mockImplementation(
      async (path: string, options?: { method?: string }) => {
        if (path === "me") return { id: "admin-1", role: "ADMIN" };
        if (path === "admin/providers/pending") return [];
        if (path === "admin/providers?page=0&size=20")
          return {
            content: [],
            totalElements: 0,
            totalPages: 0,
            size: 20,
            number: 0,
          };
        if (path === "admin/users?page=0&size=100")
          return {
            content: [],
            totalElements: 0,
            totalPages: 0,
            size: 100,
            number: 0,
          };
        if (path === "catalog/categories")
          return [{ id: "repair", name: "Sửa chữa", description: "" }];
        if (
          path ===
          "admin/providers/category-requests?status=PENDING&page=0&size=20"
        ) {
          return {
            content: [
              {
                providerId: "provider-1",
                providerName: "Trần Bình",
                identityAccountId: "account-1",
                categoryId: "repair",
                status: "PENDING",
                rejectionReason: null,
                requestedAt: "2026-04-01T10:00:00Z",
              },
            ],
            totalElements: 1,
            totalPages: 1,
            size: 20,
            number: 0,
          };
        }
        if (
          path === "admin/providers/provider-1/categories/repair/approval" &&
          options?.method === "PATCH"
        )
          return undefined;
        return undefined;
      },
    );

    render(<AdminProvidersPage />);
    fireEvent.click(screen.getByRole("tab", { name: "Yêu cầu danh mục" }));
    fireEvent.change(
      await screen.findByRole("searchbox", {
        name: "Tìm yêu cầu trong trang này",
      }),
      {
        target: { value: "repair" },
      },
    );
    expect(await screen.findByText(/Sửa chữa/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Duyệt" }));
    fireEvent.click(
      await screen.findByRole("button", { name: "Duyệt danh mục" }),
    );

    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/providers/provider-1/categories/repair/approval",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({ decision: "APPROVE" }),
        }),
      ),
    );
    expect(success).toHaveBeenCalledWith("Đã duyệt danh mục nhà cung cấp.");
  });

  it("requires a reason when rejecting a category request", async () => {
    apiRequest.mockImplementation(
      async (path: string, options?: { method?: string; body?: string }) => {
        if (path === "me") return { id: "admin-1", role: "ADMIN" };
        if (path === "admin/providers/pending") return [];
        if (path === "admin/providers?page=0&size=20")
          return {
            content: [],
            totalElements: 0,
            totalPages: 0,
            size: 20,
            number: 0,
          };
        if (path === "admin/users?page=0&size=100")
          return {
            content: [],
            totalElements: 0,
            totalPages: 0,
            size: 100,
            number: 0,
          };
        if (path === "catalog/categories")
          return [{ id: "repair", name: "Sửa chữa", description: "" }];
        if (
          path ===
          "admin/providers/category-requests?status=PENDING&page=0&size=20"
        ) {
          return {
            content: [
              {
                providerId: "provider-1",
                providerName: "Trần Bình",
                identityAccountId: "account-1",
                categoryId: "repair",
                status: "PENDING",
                rejectionReason: null,
                requestedAt: "2026-04-01T10:00:00Z",
              },
            ],
            totalElements: 1,
            totalPages: 1,
            size: 20,
            number: 0,
          };
        }
        if (
          path === "admin/providers/provider-1/categories/repair/approval" &&
          options?.method === "PATCH"
        )
          return undefined;
        return undefined;
      },
    );

    render(<AdminProvidersPage />);
    fireEvent.click(screen.getByRole("tab", { name: "Yêu cầu danh mục" }));
    await screen.findByText(/Sửa chữa/);
    fireEvent.click(screen.getByRole("button", { name: "Từ chối" }));
    const rejectDialog = await screen.findByRole("dialog", {
      name: /Từ chối repair/,
    });
    fireEvent.change(within(rejectDialog).getByLabelText("Lý do"), {
      target: { value: "Thiếu giấy tờ phù hợp." },
    });
    fireEvent.click(screen.getByRole("button", { name: "Từ chối danh mục" }));

    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/providers/provider-1/categories/repair/approval",
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({
            decision: "REJECT",
            reason: "Thiếu giấy tờ phù hợp.",
          }),
        }),
      ),
    );
  });
});
