import type { AnchorHTMLAttributes } from "react";
import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

vi.mock("next/link", () => ({
  default: ({
    children,
    href,
    ...props
  }: AnchorHTMLAttributes<HTMLAnchorElement> & { href: string }) => (
    <a href={href} {...props}>
      {children}
    </a>
  ),
}));

vi.mock("@/shared/components/site-header", () => ({
  SiteHeader: () => <header />,
}));
vi.mock("@/shared/layout/footer", () => ({ Footer: () => <footer /> }));
vi.mock("@/shared/view-model/use-categories", () => ({
  useCategories: () => ({
    categories: [
      {
        id: "cleaning",
        name: "Dọn dẹp",
        description: "Chăm sóc nhà cửa.",
        icon: "sparkles",
      },
    ],
    loading: false,
    error: "",
  }),
}));

import { HomePage } from "@/features/home/view/home-page";

describe("HomePage", () => {
  it("keeps the service discovery path clear and uses loaded categories", () => {
    render(<HomePage />);

    expect(document.getElementById("content-start")).toHaveAttribute(
      "tabindex",
      "-1",
    );
    expect(
      screen.getByRole("heading", { name: /Tìm dịch vụ tốt cho/ }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: /Khám phá dịch vụ/ }),
    ).toHaveAttribute("href", "#services");
    expect(
      screen.getByRole("link", { name: "Dọn dẹp: Chăm sóc nhà cửa." }),
    ).toHaveAttribute("href", "/services/cleaning");
    expect(
      screen.getByRole("heading", {
        name: "Đặt lịch với Nhà Tốt trong 3 bước",
      }),
    ).toBeInTheDocument();
  });
});
