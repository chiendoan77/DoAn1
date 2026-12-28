import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { act, render, screen, within } from "@testing-library/react";

vi.mock("next/navigation", () => ({
  usePathname: () => "/admin/backups",
}));

import AdminLayout from "./layout";

describe("bố cục quản trị", () => {
  let emit: (frame: object) => void;
  beforeEach(() => {
    vi.stubGlobal(
      "WebSocket",
      class {
        onmessage?: (event: { data: string }) => void;
        close = vi.fn();
        constructor() {
          emit = (frame) =>
            act(() => this.onmessage?.({ data: JSON.stringify(frame) }));
        }
      },
    );
  });
  afterEach(() => vi.unstubAllGlobals());

  it("hiển thị tổng và bốn nhóm việc, giữ số cũ khi mất nguồn", () => {
    render(
      <AdminLayout>
        <main />
      </AdminLayout>,
    );
    const panel = within(
      screen.getByRole("region", { name: "Việc chờ duyệt" }),
    );
    expect(panel.getByText("Chưa nhận được số liệu")).toBeInTheDocument();
    emit({ type: "snapshot", entries: [], lastSeq: 0, status: {} });
    emit({
      type: "adminCounts",
      counts: { providers: 1, categories: 2, packages: 3, bookings: 4 },
    });
    expect(panel.getByRole("heading")).toHaveTextContent("Việc chờ duyệt 10");
    expect(
      panel.getAllByRole("definition").map((el) => el.textContent),
    ).toEqual(["1", "2", "3", "4"]);
    emit({ type: "adminCountsUnavailable" });
    expect(panel.getByText(/Mất kết nối/)).toBeInTheDocument();
    expect(panel.getByRole("heading")).toHaveTextContent("Việc chờ duyệt 10");
  });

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
