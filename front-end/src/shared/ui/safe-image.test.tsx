import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { SafeImage } from "./safe-image";

describe("SafeImage", () => {
  it("identifies a missing image URL", () => {
    render(<SafeImage src="" alt="Nhà cung cấp" className="h-20 w-20" />);

    expect(
      screen.getByRole("img", { name: "Nhà cung cấp: Chưa có ảnh" }),
    ).toBeInTheDocument();
  });

  it("identifies a URL whose image request failed", () => {
    render(
      <SafeImage
        src="https://images.example.com/provider.jpg"
        alt="Nhà cung cấp"
        className="h-20 w-20"
      />,
    );
    fireEvent.error(screen.getByRole("img", { name: "Nhà cung cấp" }));

    expect(
      screen.getByRole("img", { name: "Nhà cung cấp: Không tải được ảnh" }),
    ).toBeInTheDocument();
  });
});
