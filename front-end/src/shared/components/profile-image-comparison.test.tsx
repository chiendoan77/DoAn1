import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { ProfileImageComparison } from "@/shared/components/profile-image-comparison";

describe("ProfileImageComparison", () => {
  it("shows the existing image on the left and the selected image on the right", () => {
    render(
      <ProfileImageComparison
        currentImageUrl="https://images.example.com/current.jpg"
        selectedImageUrl="blob:preview-file"
      />,
    );

    const previews = screen.getAllByRole("figure");
    expect(
      within(previews[0]).getByRole("img", { name: "Ảnh có sẵn" }),
    ).toHaveAttribute("src", "https://images.example.com/current.jpg");
    expect(
      within(previews[1]).getByRole("img", { name: "Ảnh đang chọn" }),
    ).toHaveAttribute("src", "blob:preview-file");
  });

  it("shows clear empty states when no images exist or are selected", () => {
    render(<ProfileImageComparison />);

    expect(
      screen.getByRole("img", { name: "Ảnh có sẵn: chưa có ảnh" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("img", { name: "Ảnh đang chọn: chưa chọn ảnh" }),
    ).toBeInTheDocument();
  });
});
