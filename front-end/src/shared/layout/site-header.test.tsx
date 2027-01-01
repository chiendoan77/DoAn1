import React from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";

const mocks = vi.hoisted(() => ({
  useSession: vi.fn(),
  push: vi.fn(),
}));

vi.mock("next/navigation", () => ({
  useRouter: () => ({ push: mocks.push }),
}));

vi.mock("next/link", () => ({
  default: ({
    children,
    href,
    prefetch,
    ...props
  }: React.AnchorHTMLAttributes<HTMLAnchorElement> & {
    href: string;
    prefetch?: boolean | "auto" | null;
  }) => (
    <a
      href={href}
      data-prefetch={prefetch === undefined ? undefined : String(prefetch)}
      {...props}
    >
      {children}
    </a>
  ),
}));

vi.mock("@/shared/state/session", () => ({
  useSession: mocks.useSession,
}));

vi.mock("@/shared/view-model/use-categories", () => ({
  useCategories: vi.fn(() => ({
    categories: [
      { id: "home-care", name: "Chăm sóc nhà cửa", icon: "sparkles" },
      { id: "repair", name: "Sửa chữa", icon: "wrench" },
    ],
    loading: false,
    error: "",
  })),
}));

import { useCategories } from "@/shared/view-model/use-categories";
import { SiteHeader } from "@/shared/layout/site-header";
import { Footer } from "@/shared/layout/footer";

const pageCatalog = {
  categories: [{ id: "cleaning", name: "Dọn dẹp", description: "" }],
  loading: false,
  error: "",
};

describe("SiteHeader profile navigation", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    window.localStorage.removeItem("nhatot-admin-nav-position");
  });

  it("links customers to their standalone profile page", async () => {
    const user = userEvent.setup();
    mocks.useSession.mockReturnValue({
      account: {
        id: "customer-1",
        role: "CUSTOMER",
        fullName: "Lan",
        email: "lan@example.com",
      },
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);
    await user.click(screen.getByRole("button", { name: /Lan/ }));

    expect(screen.getByRole("link", { name: "Lịch hẹn" })).toHaveAttribute(
      "href",
      "/history",
    );
    expect(screen.getByRole("link", { name: "Hồ sơ cá nhân" })).toHaveAttribute(
      "href",
      "/account",
    );
    expect(
      screen.queryByRole("link", { name: /Trang quản trị|Quản lý gói dịch vụ/ }),
    ).not.toBeInTheDocument();
  });

  it("keeps package management in the provider avatar menu and out of service categories", async () => {
    const user = userEvent.setup();
    mocks.useSession.mockReturnValue({
      account: {
        id: "provider-1",
        role: "PROVIDER",
        fullName: "Minh",
        email: "minh@example.com",
      },
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);
    const categories = screen.getByRole("navigation", {
      name: "Danh mục dịch vụ",
    });
    expect(
      within(categories).queryByRole("link", { name: "Quản lý gói dịch vụ" }),
    ).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: /Minh/ }));

    expect(
      screen.getByRole("link", { name: "Quản lý gói dịch vụ" }),
    ).toHaveAttribute("href", "/provider-dashboard/packages");
    expect(
      screen.queryByRole("link", { name: "Trang quản trị" }),
    ).not.toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Lịch hẹn" })).toHaveAttribute(
      "href",
      "/history",
    );
    expect(
      screen.getByRole("link", { name: "Hồ sơ nhà cung cấp" }),
    ).toHaveAttribute("href", "/provider-dashboard/profile");
  });

  it("includes the customer profile link in the mobile menu", async () => {
    const user = userEvent.setup();
    mocks.useSession.mockReturnValue({
      account: {
        id: "customer-1",
        role: "CUSTOMER",
        fullName: "Lan",
        email: "lan@example.com",
      },
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);
    await user.click(screen.getByRole("button", { name: "Mở menu" }));

    expect(screen.getByRole("link", { name: "Hồ sơ cá nhân" })).toHaveAttribute(
      "href",
      "/account",
    );
  });

  it("opens a Gmail compose draft for support", () => {
    mocks.useSession.mockReturnValue({
      account: null,
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);

    expect(screen.getByRole("link", { name: "Hỗ trợ" })).toHaveAttribute(
      "href",
      "https://mail.google.com/mail/?view=cm&fs=1&to=support%40nhatot.vn&su=Y%C3%AAu%20c%E1%BA%A7u%20h%E1%BB%97%20tr%E1%BB%A3%20Nh%C3%A0%20T%E1%BB%91t",
    );
    expect(screen.getByRole("link", { name: "Hỗ trợ" })).toHaveAttribute(
      "target",
      "_blank",
    );
  });

  it("does not preload provider registration styles from the header", () => {
    mocks.useSession.mockReturnValue({
      account: null,
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);

    expect(
      screen.getByRole("link", { name: "Đăng ký đối tác" }),
    ).toHaveAttribute("data-prefetch", "false");
  });

  it("does not show a search field in the header", () => {
    mocks.useSession.mockReturnValue({
      account: null,
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);

    expect(screen.queryByRole("searchbox")).not.toBeInTheDocument();
    expect(
      screen.queryByRole("textbox", { name: /Tìm dịch vụ hoặc nhà cung cấp/ }),
    ).not.toBeInTheDocument();
  });

  it("uses the page catalog without starting a second request", () => {
    mocks.useSession.mockReturnValue({ account: null });
    render(<SiteHeader catalog={pageCatalog} />);

    expect(useCategories).toHaveBeenCalledWith(false);
    expect(screen.getByRole("link", { name: "Dọn dẹp" })).toHaveAttribute(
      "href",
      "/services/cleaning",
    );
  });

  it("shows horizontal category links separated by slashes", () => {
    mocks.useSession.mockReturnValue({
      account: null,
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);

    const navigation = screen.getByRole("navigation", {
      name: "Danh mục dịch vụ",
    });
    const category = within(navigation).getByRole("link", {
      name: "Chăm sóc nhà cửa",
    });
    expect(category).toHaveClass("min-h-10", "items-center");
    expect(category.querySelector("svg")).toHaveClass("h-4", "w-4");
    expect(navigation).toHaveTextContent(/Chăm sóc nhà cửa\s*\/\s*Sửa chữa/);
  });

  it("hides personal booking and support links but keeps booking management for admins", async () => {
    const user = userEvent.setup();
    mocks.useSession.mockReturnValue({
      account: {
        id: "admin-1",
        role: "ADMIN",
        fullName: "Admin",
        email: "admin@example.com",
      },
    });
    render(<SiteHeader />);
    expect(useCategories).toHaveBeenCalledWith(false);
    await user.click(screen.getByRole("button", { name: /Tài khoản: Admin/ }));
    expect(screen.getByRole("link", { name: "Trang quản trị" })).toHaveAttribute(
      "href",
      "/admin/providers",
    );
    expect(
      screen.queryByRole("link", { name: "Quản lý gói dịch vụ" }),
    ).not.toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "Đăng xuất" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("link", { name: /Đơn đặt lịch|Hỗ trợ|Lịch hẹn/ }),
    ).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Mở menu" }));
    expect(screen.getByRole("link", { name: "Lịch hẹn" })).toHaveAttribute(
      "href",
      "/admin/bookings",
    );
  });

  it("does not render the removed floating admin navigation", () => {
    mocks.useSession.mockReturnValue({
      account: {
        id: "admin-1",
        role: "ADMIN",
        fullName: "Admin",
        email: "admin@example.com",
      },
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);
    expect(
      screen.getByRole("link", { name: "Nhà Tốt - Trang chủ" }),
    ).toHaveAttribute("href", "/");
    expect(
      screen.queryByRole("button", { name: "Di chuyển điều hướng quản trị" }),
    ).not.toBeInTheDocument();
    expect(window.localStorage.getItem("nhatot-admin-nav-position")).toBeNull();
  });

  it("keeps partner registration available from the mobile menu", async () => {
    const user = userEvent.setup();
    mocks.useSession.mockReturnValue({
      account: null,
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);
    await user.click(screen.getByRole("button", { name: "Mở menu" }));

    const navigation = screen.getByRole("navigation", {
      name: "Điều hướng trên thiết bị di động",
    });
    expect(
      within(navigation).getByRole("link", { name: "Đăng ký đối tác" }),
    ).toHaveAttribute("href", "/register?role=PROVIDER");
  });

  it("uses the same category links in the footer without fetching them", async () => {
    const user = userEvent.setup();
    render(<Footer catalog={pageCatalog} />);
    await user.click(screen.getByText("Dịch vụ"));
    expect(screen.getByRole("link", { name: "Dọn dẹp" })).toHaveAttribute(
      "href",
      "/services/cleaning",
    );
    expect(useCategories).not.toHaveBeenCalled();
  });

  it("opens the footer support email in a new Gmail compose tab", () => {
    render(<Footer catalog={pageCatalog} />);

    expect(
      screen.getByRole("link", { name: "support@nhatot.vn" }),
    ).toHaveAttribute(
      "href",
      "https://mail.google.com/mail/?view=cm&fs=1&to=support%40nhatot.vn&su=Y%C3%AAu%20c%E1%BA%A7u%20h%E1%BB%97%20tr%E1%BB%A3%20Nh%C3%A0%20T%E1%BB%91t",
    );
    expect(
      screen.getByRole("link", { name: "support@nhatot.vn" }),
    ).toHaveAttribute("target", "_blank");
  });

  it("does not preload provider registration styles from the footer", () => {
    render(<Footer catalog={pageCatalog} />);

    expect(
      screen.getByRole("link", { name: "Trở thành đối tác" }),
    ).toHaveAttribute("data-prefetch", "false");
  });
});
