import React from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { ProviderPackagesPage } from "@/features/catalog/provider-packages-page";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  router: { replace: vi.fn() },
}));

const providerProfile = {
  id: "provider-profile",
  fullName: "Nhà cung cấp",
  phoneNumber: "0901234567",
  categoryIds: ["cleaning"],
  categories: [{ id: "cleaning", name: "Dọn dẹp", description: "" }],
  address: "Hà Nội",
  imageUrl: "https://example.com/provider.jpg",
  description: "Dịch vụ nhà ở",
  status: "APPROVED",
  rating: 0,
  reviewCount: 0,
  demoData: false,
  rejectionReason: null,
};

vi.mock("@/lib/api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/api")>();
  return { ...actual, apiRequest: mocks.apiRequest };
});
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
      if (path === "me") return { role: "PROVIDER", phoneNumber: "0901111222" };
      if (path === "services/categories") return [{ id: "cleaning", name: "Dọn dẹp" }];
      if (path === "provider/packages/my?page=0&size=100") return { content: [] };
      if (path === "provider/profile") return providerProfile;
      return {};
    });
  });

  it("uses the provider's profile phone as a read-only package value", async () => {
    await renderPage();
    const phone = await screen.findByRole("textbox", { name: /Số điện thoại hiển thị trên gói/ }) as HTMLInputElement;

    expect(phone).toHaveValue(providerProfile.phoneNumber);
    expect(phone).toHaveAttribute("readonly");

    fireEvent.change(screen.getByLabelText("Tên gói"), { target: { value: "Gói vệ sinh" } });
    fireEvent.change(screen.getByLabelText("Giá cố định (VND)"), { target: { value: "150000" } });
    fireEvent.change(screen.getByLabelText("Thời lượng (phút)"), { target: { value: "60" } });
    fireEvent.change(screen.getByLabelText("Mô tả"), { target: { value: "Vệ sinh nhà ở" } });
    const form = screen.getByRole("button", { name: "Tạo bản nháp" }).closest("form");
    fireEvent.submit(form!);

    await waitFor(() => expect(mocks.apiRequest).toHaveBeenCalledWith("provider/packages", expect.objectContaining({
      method: "POST",
      body: expect.stringContaining(`"providerPhone":"${providerProfile.phoneNumber}"`),
    })));
  });

  it("uses the registered account phone when a legacy profile has no phone", async () => {
    const accountPhone = "0901111222";
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "PROVIDER", phoneNumber: accountPhone };
      if (path === "services/categories") return [{ id: "cleaning", name: "Dọn dẹp" }];
      if (path === "provider/packages/my?page=0&size=100") return { content: [] };
      if (path === "provider/profile") return { ...providerProfile, phoneNumber: null };
      return {};
    });

    await renderPage();
    const phone = await screen.findByRole("textbox", { name: /Số điện thoại hiển thị trên gói/ }) as HTMLInputElement;

    expect(phone).toHaveValue(accountPhone);
    expect(phone).toHaveAttribute("readonly");

    fireEvent.change(screen.getByLabelText("Tên gói"), { target: { value: "Gói vệ sinh" } });
    fireEvent.change(screen.getByLabelText("Giá cố định (VND)"), { target: { value: "150000" } });
    fireEvent.change(screen.getByLabelText("Thời lượng (phút)"), { target: { value: "60" } });
    fireEvent.change(screen.getByLabelText("Mô tả"), { target: { value: "Vệ sinh nhà ở" } });
    const form = screen.getByRole("button", { name: "Tạo bản nháp" }).closest("form");
    fireEvent.submit(form!);

    await waitFor(() => expect(mocks.apiRequest).toHaveBeenCalledWith("provider/packages", expect.objectContaining({
      method: "POST",
      body: expect.stringContaining(`"providerPhone":"${accountPhone}"`),
    })));
  });

  it("prevents package creation when neither profile nor account has a phone number", async () => {
    mocks.apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "PROVIDER", phoneNumber: "" };
      if (path === "services/categories") return [{ id: "cleaning", name: "Dọn dẹp" }];
      if (path === "provider/packages/my?page=0&size=100") return { content: [] };
      if (path === "provider/profile") return { ...providerProfile, phoneNumber: null };
      return {};
    });

    await renderPage();

    expect(await screen.findByRole("textbox", { name: /Số điện thoại hiển thị trên gói/ })).toHaveValue("");
    expect(screen.getByRole("button", { name: "Tạo bản nháp" })).toBeDisabled();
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
