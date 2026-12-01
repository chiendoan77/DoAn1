import React from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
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

import { SiteHeader } from "@/shared/components/site-header";
import { Footer } from "@/shared/layout/footer";

describe("SiteHeader profile navigation", () => {
  beforeEach(() => {
    vi.clearAllMocks();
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
      "/provider/profile",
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
