/**
 * Unit tests cho AuthForm.
 * Mock next/navigation, next/link và apiRequest để cô lập UI logic.
 */
import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import React from "react";

// ── Mocks ─────────────────────────────────────────────────────────────────────
const mockPush = vi.fn();
vi.mock("next/navigation", () => ({
  useRouter: () => ({ push: mockPush }),
  useSearchParams: () => new URLSearchParams(window.location.search),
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

const mockApiRequest = vi.fn();
vi.mock("@/lib/client/api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/client/api")>();
  return {
    ...actual,
    apiRequest: (...args: unknown[]) => mockApiRequest(...args),
    uploadProfileImage: (path: string, file: File) =>
      mockApiRequest(path, { method: "POST", body: file }),
  };
});

const getCategories = vi.fn();
vi.mock("@/shared/model/categories", () => ({
  getCategories: () => getCategories(),
}));

beforeEach(() => {
  getCategories.mockReset().mockResolvedValue([
    {
      id: "home-care",
      name: "Chăm sóc nhà cửa",
      description: "",
      icon: "sparkles",
    },
  ]);
});

const mockRefresh = vi.fn();
vi.mock("@/shared/state/session", () => ({
  useSession: () => ({ refresh: mockRefresh }),
}));

import { AuthForm } from "./auth-form";

// helper: lấy password input bằng id
function getPasswordInput() {
  return document.getElementById("password") as HTMLInputElement;
}
function getLoginIdentifierInput() {
  return document.getElementById("email") as HTMLInputElement;
}

describe("AuthForm — mode login", () => {
  afterEach(() => {
    window.history.replaceState({}, "", "/login");
  });

  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("nút đăng nhập hiển thị đúng", () => {
    render(<AuthForm mode="login" />);
    expect(
      screen.getByRole("button", { name: /đăng nhập/i }),
    ).toBeInTheDocument();
    expect(getCategories).not.toHaveBeenCalled();
  });

  it("hiển thị input password với type=password mặc định", () => {
    render(<AuthForm mode="login" />);
    expect(getPasswordInput()).toHaveAttribute("type", "password");
  });

  it("submit đăng nhập gọi apiRequest auth/login", async () => {
    mockApiRequest.mockResolvedValueOnce({
      account: { role: "CUSTOMER" },
      accessToken: "tok",
    });

    render(<AuthForm mode="login" />);
    await userEvent.type(getLoginIdentifierInput(), "customer@example.com");
    await userEvent.type(getPasswordInput(), "Password123");
    await userEvent.click(screen.getByRole("button", { name: /đăng nhập/i }));

    await waitFor(() => {
      expect(mockApiRequest).toHaveBeenCalledWith(
        "auth/login",
        expect.objectContaining({ method: "POST" }),
      );
    });
  });

  it("CUSTOMER được chuyển về trang chủ sau khi đăng nhập thành công", async () => {
    mockApiRequest.mockResolvedValueOnce({
      account: { role: "CUSTOMER" },
      accessToken: "tok",
    });

    render(<AuthForm mode="login" />);
    await userEvent.type(getLoginIdentifierInput(), "customer@example.com");
    await userEvent.type(getPasswordInput(), "Password123");
    await userEvent.click(screen.getByRole("button", { name: /đăng nhập/i }));

    await waitFor(() => {
      expect(mockPush).toHaveBeenCalledWith("/");
    });
    expect(mockRefresh).toHaveBeenCalledOnce();
  });

  it.each([
    ["/account", "/account"],
    ["//example.com", "/"],
    ["https://example.com", "/"],
  ])(
    "kiểm tra đường dẫn next sau khi đăng nhập: %s",
    async (next, expected) => {
      window.history.replaceState(
        {},
        "",
        "/login?next=" + encodeURIComponent(next),
      );
      mockApiRequest.mockResolvedValueOnce({
        account: { role: "CUSTOMER" },
        accessToken: "tok",
      });

      render(<AuthForm mode="login" />);
      await userEvent.type(getLoginIdentifierInput(), "customer@example.com");
      await userEvent.type(getPasswordInput(), "Password123");
      await userEvent.click(screen.getByRole("button", { name: /đăng nhập/i }));

      await waitFor(() => {
        expect(mockPush).toHaveBeenCalledWith(expected);
      });
    },
  );

  it.each([
    ["ADMIN", "", "/admin/providers"],
    ["PROVIDER", "", "/provider-dashboard/packages"],
    ["PROVIDER", "//example.com", "/provider-dashboard/packages"],
    ["ADMIN", "/\\example.com", "/admin/providers"],
    ["PROVIDER", "/provider-dashboard/profile", "/provider-dashboard/profile"],
    ["ADMIN", "/admin/accounts", "/admin/accounts"],
  ])("điều hướng %s sau đăng nhập với next=%s", async (role, next, expected) => {
    if (next) {
      window.history.replaceState(
        {},
        "",
        "/login?next=" + encodeURIComponent(next),
      );
    }
    mockApiRequest.mockResolvedValueOnce({ account: { role } });

    render(<AuthForm mode="login" />);
    await userEvent.type(getLoginIdentifierInput(), "user@example.com");
    await userEvent.type(getPasswordInput(), "Admin123");
    await userEvent.click(screen.getByRole("button", { name: /đăng nhập/i }));

    await waitFor(() => {
      expect(mockPush).toHaveBeenCalledWith(expected);
    });
  });

  it("hiển thị thông báo lỗi khi đăng nhập thất bại", async () => {
    mockApiRequest.mockRejectedValueOnce(
      new Error("Thông tin đăng nhập không chính xác."),
    );

    render(<AuthForm mode="login" />);
    await userEvent.type(getLoginIdentifierInput(), "wrong@example.com");
    await userEvent.type(getPasswordInput(), "WrongPass");
    await userEvent.click(screen.getByRole("button", { name: /đăng nhập/i }));

    await waitFor(() => {
      expect(
        screen.getByText(/thông tin đăng nhập không chính xác/i),
      ).toBeInTheDocument();
    });
  });

  it("nút hiện/ẩn mật khẩu thay đổi type của input", async () => {
    render(<AuthForm mode="login" />);
    const pwInput = getPasswordInput();
    expect(pwInput).toHaveAttribute("type", "password");

    // Nút toggle có aria-label "Hiện mật khẩu"
    const toggleBtn = screen.getByRole("button", { name: /hiện mật khẩu/i });
    await userEvent.click(toggleBtn);
    expect(pwInput).toHaveAttribute("type", "text");

    // Click lại để ẩn
    await userEvent.click(screen.getByRole("button", { name: /ẩn mật khẩu/i }));
    expect(pwInput).toHaveAttribute("type", "password");
  });
});

describe("AuthForm — mode register", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockApiRequest.mockReset();
  });

  it("hiển thị role selector khi mode=register", () => {
    render(<AuthForm mode="register" />);
    expect(screen.getByText("Khách hàng")).toBeInTheDocument();
    expect(screen.getByText("Nhà cung cấp")).toBeInTheDocument();
    expect(getCategories).not.toHaveBeenCalled();
  });

  it("CUSTOMER không hiển thị trường Địa chỉ/khu vực của provider", () => {
    render(<AuthForm mode="register" defaultRole="CUSTOMER" />);
    expect(document.getElementById("providerAddress")).toBeNull();
  });

  it("chỉ tải danh mục khi chuyển sang đăng ký nhà cung cấp", async () => {
    render(<AuthForm mode="register" />);
    expect(getCategories).not.toHaveBeenCalled();
    await userEvent.click(screen.getByText("Nhà cung cấp"));
    expect(await screen.findByRole("checkbox")).toBeInTheDocument();
    expect(getCategories).toHaveBeenCalledTimes(1);
  });

  it("PROVIDER hiển thị trường địa chỉ provider", async () => {
    render(<AuthForm mode="register" defaultRole="PROVIDER" />);
    await screen.findByRole("checkbox");
    expect(document.getElementById("providerAddress")).toBeInTheDocument();
    expect(
      screen.getByRole("img", { name: "Ảnh có sẵn: chưa có ảnh" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("img", { name: "Ảnh đang chọn: chưa chọn ảnh" }),
    ).toBeInTheDocument();
  });

  it("xác thực email trước khi đăng nhập và tạo hồ sơ khách hàng", async () => {
    mockApiRequest
      .mockResolvedValueOnce({})
      .mockResolvedValueOnce({})
      .mockResolvedValueOnce({ account: { role: "CUSTOMER" } })
      .mockResolvedValueOnce({});
    const user = userEvent.setup();
    render(<AuthForm mode="register" defaultRole="CUSTOMER" />);

    await user.type(document.getElementById("fullName")!, "Nguyen An");
    await user.type(document.getElementById("username")!, "nguyen.an");
    await user.type(document.getElementById("email")!, "customer@example.com");
    await user.type(document.getElementById("phoneNumber")!, "0901234567");
    await user.type(document.getElementById("address")!, "Ha Noi");
    await user.type(getPasswordInput(), "Password123");
    await user.click(screen.getByRole("button", { name: /tạo tài khoản/i }));

    const verificationCode = await screen.findByLabelText(/mã xác thực email/i);
    expect(mockApiRequest).not.toHaveBeenCalledWith(
      "auth/login",
      expect.anything(),
    );
    await user.type(verificationCode, "87654321");
    await user.click(screen.getByRole("button", { name: /xác thực email/i }));

    await waitFor(() => {
      expect(mockApiRequest).toHaveBeenCalledWith(
        "customer/profile",
        expect.objectContaining({
          method: "PUT",
          body: expect.stringContaining('"displayName":"Nguyen An"'),
        }),
      );
    });
  });

  it("gửi tên và số điện thoại hồ sơ khi đăng ký provider", async () => {
    mockApiRequest
      .mockResolvedValueOnce({})
      .mockResolvedValueOnce({
        message:
          "Nếu tài khoản cần xác thực, mã sẽ được gửi đến email đã đăng ký.",
      })
      .mockResolvedValueOnce({})
      .mockResolvedValueOnce({ account: { role: "PROVIDER" } })
      .mockResolvedValueOnce({
        imageUrl: "https://images.example.com/provider",
      })
      .mockResolvedValueOnce({ status: "PENDING" });
    const user = userEvent.setup();
    render(<AuthForm mode="register" defaultRole="PROVIDER" />);

    await user.type(document.getElementById("fullName")!, "Nguyen An");
    await user.type(document.getElementById("username")!, "nguyen.an");
    await user.type(document.getElementById("email")!, "provider@example.com");
    await user.type(document.getElementById("phoneNumber")!, "0901234567");
    await user.type(document.getElementById("providerAddress")!, "Ha Noi");
    const providerImageInput = document.getElementById(
      "imageFile",
    ) as HTMLInputElement;
    await user.upload(
      providerImageInput,
      new File(["image"], "provider.jpg", { type: "image/jpeg" }),
    );
    await user.type(
      document.getElementById("description")!,
      "Dich vu gia dinh",
    );
    await user.type(document.getElementById("password")!, "Password123");
    await user.click(screen.getByRole("checkbox"));
    await user.click(screen.getByRole("button", { name: /tạo tài khoản/i }));

    const verificationCode = await screen.findByLabelText(/mã xác thực email/i);
    expect(verificationCode).toHaveFocus();
    expect(screen.getByText(/mã xác thực đã được gửi/i)).toBeInTheDocument();
    expect(mockApiRequest).not.toHaveBeenCalledWith(
      "auth/login",
      expect.anything(),
    );
    await user.click(screen.getByRole("button", { name: /gửi lại mã/i }));
    await waitFor(() => {
      expect(mockApiRequest).toHaveBeenCalledWith(
        "auth/email-verification/resend",
        expect.objectContaining({
          method: "POST",
          body: expect.stringContaining("provider@example.com"),
        }),
      );
    });
    await user.type(verificationCode, "00123456");
    await user.click(screen.getByRole("button", { name: /xác thực email/i }));

    expect(mockApiRequest).toHaveBeenCalledWith(
      "auth/email-verification/verify",
      expect.objectContaining({
        method: "POST",
        body: expect.stringContaining('"code":"00123456"'),
      }),
    );
    expect(mockApiRequest).toHaveBeenCalledWith(
      "auth/login",
      expect.objectContaining({ method: "POST" }),
    );

    await waitFor(() => {
      expect(mockApiRequest).toHaveBeenCalledWith(
        "provider/applications",
        expect.objectContaining({
          method: "POST",
          body: expect.stringContaining('"fullName":"Nguyen An"'),
        }),
      );
    });
    const applicationCall = mockApiRequest.mock.calls.find(
      ([path]) => path === "provider/applications",
    );
    expect(JSON.parse(applicationCall?.[1]?.body ?? "{}")).toMatchObject({
      fullName: "Nguyen An",
      phoneNumber: "0901234567",
      categoryIds: ["home-care"],
      imageUrl: "https://images.example.com/provider",
    });
    expect(screen.getByRole("link", { name: "Xem hồ sơ" })).toHaveAttribute(
      "href",
      "/provider-dashboard/profile",
    );
  });

  it("yêu cầu chọn danh mục trước khi nộp hồ sơ nhà cung cấp", async () => {
    render(<AuthForm mode="register" defaultRole="PROVIDER" />);
    fireEvent.submit(document.querySelector("form")!);
    expect(
      await screen.findByText(/chọn ít nhất một danh mục/i),
    ).toBeInTheDocument();
    expect(mockApiRequest).not.toHaveBeenCalled();
  });

  it("form đăng ký hiển thị nút Đăng ký và có đủ field bắt buộc", () => {
    const { container } = render(
      <AuthForm mode="register" defaultRole="CUSTOMER" />,
    );
    // Các field bắt buộc phải có
    expect(container.querySelector("#fullName")).toBeInTheDocument();
    expect(container.querySelector("#username")).toBeInTheDocument();
    expect(container.querySelector("#email")).toBeInTheDocument();
    expect(container.querySelector("#phoneNumber")).toBeInTheDocument();
    expect(container.querySelector("#password")).toBeInTheDocument();
    // Nút submit
    expect(
      screen.getByRole("button", { name: /tạo tài khoản/i }),
    ).toBeInTheDocument();
  });
});
