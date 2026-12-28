import { describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";

vi.mock("next/navigation", () => ({
  usePathname: () => "/admin/backups",
}));

import AdminLayout from "./layout";

describe("bố cục quản trị", () => {
  it("đánh dấu mục hiện tại và cung cấp nhóm điều hướng", () => {
    render(
      <AdminLayout>
        <main>Nội dung quản trị</main>
      </AdminLayout>,
    );

    expect(
      screen.getByRole("navigation", { name: "Điều hướng quản trị" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Sao lưu" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });
});
