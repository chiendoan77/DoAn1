import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ProviderCard } from "@/shared/components/provider-card";

describe("ProviderCard", () => {
  it("shows provider details and exposes selection as a button action", () => {
    const onClick = vi.fn();

    render(
      <ProviderCard
        imageUrl="https://example.com/provider.jpg"
        rating={4.5}
        reviewCount={12}
        name="Nhà cung cấp"
        address="Hà Nội"
        description="Dịch vụ chăm sóc nhà cửa"
        selected
        onClick={onClick}
      />,
    );

    expect(screen.getByText("4.5 sao (12 đánh giá)")).toBeInTheDocument();
    expect(screen.getByText("Dịch vụ chăm sóc nhà cửa")).toBeInTheDocument();
    const card = screen.getByRole("button", {
      name: /Bỏ chọn nhà cung cấp Nhà cung cấp, 4.5 sao/,
    });
    expect(card).toHaveAttribute("aria-pressed", "true");

    fireEvent.click(card);
    expect(onClick).toHaveBeenCalledOnce();
  });
});
