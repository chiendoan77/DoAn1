import React from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, within } from "@testing-library/react";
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
  }: React.AnchorHTMLAttributes<HTMLAnchorElement> & { href: string; prefetch?: boolean | "auto" | null }) => (
    <a href={href} data-prefetch={prefetch === undefined ? undefined : String(prefetch)} {...props}>{children}</a>
  ),
}));

vi.mock("@/shared/state/session", () => ({
  useSession: mocks.useSession,
}));

vi.mock("@/shared/hooks/use-categories", () => ({
  useCategories: () => ({
    categories: [
      { id: "home-care", name: "Chăm sóc nhà cửa", icon: "sparkles" },
      { id: "repair", name: "Sửa chữa", icon: "wrench" },
    ],
    loading: false,
    error: "",
  }),
}));

import { SiteHeader } from "@/shared/components/site-header";
import { Footer } from "@/shared/layout/footer";

describe("SiteHeader profile navigation", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    window.localStorage.removeItem("nhatot-admin-nav-position");
  });

  it("links customers to their standalone profile page", async () => {
    const user = userEvent.setup();
    mocks.useSession.mockReturnValue({
      account: { id: "customer-1", role: "CUSTOMER", fullName: "Lan", email: "lan@example.com" },
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);
    await user.click(screen.getByRole("button", { name: /Lan/ }));

    expect(screen.getByRole("link", { name: "Hồ sơ cá nhân" })).toHaveAttribute(
      "href",
      "/account",
    );
  });

  it("links providers to the provider profile editor", async () => {
    const user = userEvent.setup();
    mocks.useSession.mockReturnValue({
      account: { id: "provider-1", role: "PROVIDER", fullName: "Minh", email: "minh@example.com" },
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);
    await user.click(screen.getByRole("button", { name: /Minh/ }));

    expect(screen.getByRole("link", { name: "Hồ sơ nhà cung cấp" })).toHaveAttribute(
      "href",
      "/provider-dashboard/profile",
    );
  });

  it("includes the customer profile link in the mobile menu", async () => {
    const user = userEvent.setup();
    mocks.useSession.mockReturnValue({
      account: { id: "customer-1", role: "CUSTOMER", fullName: "Lan", email: "lan@example.com" },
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
    expect(screen.getByRole("link", { name: "Hỗ trợ" })).toHaveAttribute("target", "_blank");
  });

  it("does not preload provider registration styles from the header", () => {
    mocks.useSession.mockReturnValue({
      account: null,
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);

    expect(screen.getByRole("link", { name: "Đăng ký đối tác" })).toHaveAttribute("data-prefetch", "false");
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
    expect(screen.queryByRole("textbox", { name: /Tìm dịch vụ hoặc nhà cung cấp/ })).not.toBeInTheDocument();
  });

  it("shows horizontal category links separated by slashes", () => {
    mocks.useSession.mockReturnValue({
      account: null,
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);

    const navigation = screen.getByRole("navigation", { name: "Danh mục dịch vụ" });
    const category = within(navigation).getByRole("link", { name: "Chăm sóc nhà cửa" });
    expect(category).toHaveClass("min-h-10", "items-center");
    expect(category.querySelector("svg")).toHaveClass("h-4", "w-4");
    expect(navigation).toHaveTextContent(/Chăm sóc nhà cửa\s*\/\s*Sửa chữa/);
  });

  it("shows admin destinations in the collapsible left navigation", async () => {
    const user = userEvent.setup();
    mocks.useSession.mockReturnValue({
      account: { id: "admin-1", role: "ADMIN", fullName: "Admin", email: "admin@example.com" },
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);

    const navigation = screen.getByRole("navigation", { name: "Điều hướng quản trị" });
    const rail = navigation.closest("aside");
    const toggle = screen.getByRole("button", { name: "Mở rộng điều hướng quản trị" });
    expect(toggle).toHaveAttribute("aria-expanded", "false");
    expect(rail).toHaveClass("left-0", "rounded-r-lg");
    expect(rail).not.toHaveClass("right-0");
    expect(screen.getByRole("link", { name: "Nhà Tốt - Trang chủ" })).toHaveAttribute("href", "/");
    expect(within(navigation).queryByRole("link", { name: /Trang chủ/ })).not.toBeInTheDocument();
    expect(within(navigation).getByRole("link", { name: "Tài khoản" })).toHaveAttribute("href", "/admin/accounts");
    expect(within(navigation).getByRole("link", { name: "Sao lưu" })).toHaveAttribute("href", "/admin/backups");

    await user.click(toggle);
    expect(screen.getByRole("button", { name: "Thu gọn điều hướng quản trị" })).toHaveAttribute("aria-expanded", "true");
  });

  it("lets admins drag and persist the navigation rail position", () => {
    mocks.useSession.mockReturnValue({
      account: { id: "admin-1", role: "ADMIN", fullName: "Admin", email: "admin@example.com" },
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);

    const handle = screen.getByRole("button", { name: "Di chuyển điều hướng quản trị" });
    const rail = screen.getByRole("navigation", { name: "Điều hướng quản trị" }).closest("aside");
    fireEvent.pointerDown(handle, { button: 0, pointerId: 1, clientX: 10, clientY: 20 });
    fireEvent.pointerMove(handle, { pointerId: 1, clientX: 100, clientY: 200 });
    fireEvent.pointerUp(handle, { pointerId: 1, clientX: 100, clientY: 200 });

    expect(rail).toHaveStyle({ left: "90px", top: "180px" });
    expect(window.localStorage.getItem("nhatot-admin-nav-position")).toBe("90,180");
  });

  it("restores the saved navigation rail position", () => {
    window.localStorage.setItem("nhatot-admin-nav-position", "40,80");
    mocks.useSession.mockReturnValue({
      account: { id: "admin-1", role: "ADMIN", fullName: "Admin", email: "admin@example.com" },
      customerProfile: null,
      providerProfile: null,
      signOut: vi.fn(),
    });

    render(<SiteHeader />);

    const rail = screen.getByRole("navigation", { name: "Điều hướng quản trị" }).closest("aside");
    expect(rail).toHaveStyle({ left: "40px", top: "80px" });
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

    const navigation = screen.getByRole("navigation", { name: "Điều hướng trên thiết bị di động" });
    expect(within(navigation).getByRole("link", { name: "Đăng ký đối tác" })).toHaveAttribute(
      "href",
      "/register?role=PROVIDER",
    );
  });

  it("opens the footer support email in a new Gmail compose tab", () => {
    render(<Footer />);

    expect(screen.getByRole("link", { name: "support@nhatot.vn" })).toHaveAttribute(
      "href",
      "https://mail.google.com/mail/?view=cm&fs=1&to=support%40nhatot.vn&su=Y%C3%AAu%20c%E1%BA%A7u%20h%E1%BB%97%20tr%E1%BB%A3%20Nh%C3%A0%20T%E1%BB%91t",
    );
    expect(screen.getByRole("link", { name: "support@nhatot.vn" })).toHaveAttribute("target", "_blank");
  });

  it("does not preload provider registration styles from the footer", () => {
    render(<Footer />);

    expect(screen.getByRole("link", { name: "Trở thành đối tác" })).toHaveAttribute("data-prefetch", "false");
  });
});
