import React from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import { ProviderPackagesPage } from "@/features/catalog/provider-packages-page";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  router: { replace: vi.fn() },
}));

vi.mock("@/lib/api", () => ({ apiRequest: mocks.apiRequest }));
vi.mock("next/navigation", () => ({ useRouter: () => mocks.router }));
vi.mock("next/link", () => ({
  default: ({ children, href, ...props }: React.AnchorHTMLAttributes<HTMLAnchorElement> & { href: string }) => (
    <a href={href} {...props}>{children}</a>
  ),
}));
vi.mock("@/shared/components/site-header", () => ({ SiteHeader: () => <header /> }));
vi.mock("@/shared/ui/confirm-dialog", () => ({ ConfirmDialog: () => null }));
vi.mock("@/shared/ui/toast", () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }));

async function renderPage() {
  render(<ProviderPackagesPage />);
  await screen.findByRole("heading", { name: "Gói dịch vụ của tôi" });
}

describe("provider package creation validation", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "PROVIDER" };
      if (path === "services/categories") return [{ id: "cleaning", name: "Dọn dẹp" }];
      if (path === "provider/packages/my?page=0&size=100") return { content: [] };
      return {};
    });
  });

  it("rejects phone numbers outside the Catalog API format", async () => {
    await renderPage();
    const phone = screen.getByRole("textbox", { name: /Số điện thoại hiển thị/ }) as HTMLInputElement;
    const pattern = phone.getAttribute("pattern");
    expect(pattern).toBe("(?=(?:\\D*\\d){8,15}\\D*$)[+0-9() .-]{8,32}");
    const phonePattern = new RegExp(`^(?:${pattern})$`);

    expect(phonePattern.test("1234")).toBe(false);
    expect(phonePattern.test("+84901234567")).toBe(true);
  });

  it("rejects durations above the Catalog maximum", async () => {
    await renderPage();
    const duration = screen.getByRole("spinbutton", { name: "Thời lượng (phút)" }) as HTMLInputElement;

    duration.value = "1441";
    expect(duration.checkValidity()).toBe(false);

    duration.value = "1440";
    expect(duration.checkValidity()).toBe(true);
  });

  it("rejects prices above the Catalog integer precision", async () => {
    await renderPage();
    const price = screen.getByRole("spinbutton", { name: "Giá cố định (VND)" }) as HTMLInputElement;

    price.value = "10000000000";
    expect(price.checkValidity()).toBe(false);

    price.value = "9999999999";
    expect(price.checkValidity()).toBe(true);
  });
});
