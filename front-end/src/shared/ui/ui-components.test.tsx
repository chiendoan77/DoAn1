/**
 * Unit tests for shared UI components: Button, FormField, ConfirmDialog.
 * Dialog sử dụng native <dialog> showModal() — được mock để jsdom có thể render.
 */
import { describe, it, expect, vi, beforeAll } from "vitest";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Activity } from "react";
import { Dialog } from "./dialog";

// ── Mock native dialog methods (jsdom không implement showModal/close) ──────
beforeAll(() => {
  HTMLDialogElement.prototype.showModal = vi.fn(function (
    this: HTMLDialogElement,
  ) {
    this.setAttribute("open", "");
  });
  HTMLDialogElement.prototype.close = vi.fn(function (this: HTMLDialogElement) {
    this.removeAttribute("open");
  });
});

describe("Thành phần giao diện dùng chung", () => {
  it("đóng dialog khi Next.js ẩn trang nhưng vẫn giữ DOM", () => {
    const modal = (
      <Dialog open title="Đăng nhập" onClose={vi.fn()}>
        Tiếp tục
      </Dialog>
    );
    const { rerender } = render(<Activity mode="visible">{modal}</Activity>);
    const dialog = screen.getByRole("dialog", { name: "Đăng nhập" });
    expect(dialog).toHaveAttribute("open");
    rerender(<Activity mode="hidden">{modal}</Activity>);
    expect(dialog).toBeInTheDocument();
    expect(dialog).not.toHaveAttribute("open");
  });

  it("Tabs dùng ARIA và đánh dấu tab hiện tại", async () => {
    const onChange = vi.fn();
    render(
      <Tabs
        label="Chức năng"
        value="one"
        onChange={onChange}
        tabs={[
          { id: "one", label: "Một" },
          { id: "two", label: "Hai" },
        ]}
      />,
    );
    expect(screen.getByRole("tab", { name: "Một" })).toHaveAttribute(
      "aria-selected",
      "true",
    );
    await userEvent.click(screen.getByRole("tab", { name: "Hai" }));
    expect(onChange).toHaveBeenCalledWith("two");
  });

  it("PageHeader có h1 và EmptyState có hành động", () => {
    render(
      <>
        <PageHeader
          title="Lịch hẹn"
          description="Danh sách lịch hẹn."
          action={<Button>Thêm lịch</Button>}
        />
        <EmptyState
          title="Chưa có lịch hẹn."
          action={<Button>Đặt lịch</Button>}
        />
      </>,
    );
    expect(
      screen.getByRole("heading", { level: 1, name: "Lịch hẹn" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "Đặt lịch" }),
    ).toBeInTheDocument();
  });

  it("ResponsiveTable có caption được thay bằng aria-label và th có scope", () => {
    render(
      <ResponsiveTable label="Danh sách gói" headers={[{ label: "Tên gói" }]}>
        <tr>
          <td>Gói cơ bản</td>
        </tr>
      </ResponsiveTable>,
    );
    expect(
      screen.getByRole("table", { name: "Danh sách gói" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("columnheader", { name: "Tên gói" }),
    ).toHaveAttribute("scope", "col");
  });
});

// ─── Button ──────────────────────────────────────────────────────────────────
import { Button } from "./button";
import { Tabs } from "./tabs";
import { EmptyState } from "./empty-state";
import { PageHeader } from "./page-header";
import { ResponsiveTable } from "./responsive-table";

describe("Button", () => {
  it("hiển thị label và gọi onClick", async () => {
    const handler = vi.fn();
    render(<Button onClick={handler}>Xác nhận</Button>);
    await userEvent.click(screen.getByRole("button", { name: "Xác nhận" }));
    expect(handler).toHaveBeenCalledTimes(1);
  });

  it("disabled khi loading=true và hiển thị spinner", () => {
    render(<Button loading>Đang xử lý</Button>);
    const btn = screen.getByRole("button");
    expect(btn).toBeDisabled();
    expect(btn).toHaveAttribute("aria-busy", "true");
    // spinner có aria-hidden
    expect(document.querySelector('[aria-hidden="true"]')).toBeInTheDocument();
  });

  it("marks destructive actions with a warning", () => {
    render(<Button variant="destructive">Xóa</Button>);
    const btn = screen.getByRole("button", { name: "Xóa" });
    expect(btn).toHaveClass("destructive");
    expect(btn.querySelector("svg")).toBeInTheDocument();
  });

  it("không gọi onClick khi disabled", async () => {
    const handler = vi.fn();
    render(
      <Button disabled onClick={handler}>
        Hủy
      </Button>,
    );
    await userEvent.click(screen.getByRole("button"));
    expect(handler).not.toHaveBeenCalled();
  });
});

// ─── FormField ───────────────────────────────────────────────────────────────
import { FormField } from "./form-field";

describe("FormField", () => {
  it("hiển thị label và liên kết htmlFor", () => {
    render(
      <FormField label="Email" htmlFor="email">
        <input id="email" />
      </FormField>,
    );
    const label = screen.getByText("Email");
    expect(label.tagName).toBe("LABEL");
    expect(label).toHaveAttribute("for", "email");
  });

  it("hiển thị thông báo lỗi với role alert", () => {
    render(
      <FormField
        label="Email"
        htmlFor="email"
        error="Email không đúng định dạng."
      >
        <input id="email" />
      </FormField>,
    );
    const alert = screen.getByRole("alert");
    expect(alert).toHaveTextContent("Email không đúng định dạng.");
  });

  it("hiển thị helper text khi không có lỗi", () => {
    render(
      <FormField label="Email" htmlFor="email" helper="Dùng địa chỉ hợp lệ.">
        <input id="email" />
      </FormField>,
    );
    expect(screen.getByText("Dùng địa chỉ hợp lệ.")).toBeInTheDocument();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });
});

// ─── ConfirmDialog ───────────────────────────────────────────────────────────
import { ConfirmDialog } from "./confirm-dialog";

describe("ConfirmDialog", () => {
  it("dùng nền, viền và bóng rõ cho hộp thoại", () => {
    render(
      <ConfirmDialog
        open
        title="Xác nhận thao tác"
        description="Nội dung cần xác nhận."
        confirmLabel="Xác nhận"
        onCancel={vi.fn()}
        onConfirm={vi.fn()}
      />,
    );
    const dialog = screen.getByRole("dialog", { name: "Xác nhận thao tác" });
    expect(dialog).toHaveClass(
      "border-2",
      "border-border-strong",
      "bg-surface",
      "shadow-lg",
    );
  });

  it("hiển thị tiêu đề và mô tả khi open=true", () => {
    render(
      <ConfirmDialog
        open
        title="Xác nhận hủy"
        description="Hành động này không thể hoàn tác."
        confirmLabel="Hủy lịch"
        onCancel={vi.fn()}
        onConfirm={vi.fn()}
      />,
    );
    expect(screen.getByText("Xác nhận hủy")).toBeInTheDocument();
    expect(
      screen.getByText("Hành động này không thể hoàn tác."),
    ).toBeInTheDocument();
  });

  it("gọi onCancel khi nhấn nút Hủy", async () => {
    const onCancel = vi.fn();
    render(
      <ConfirmDialog
        open
        title="Xóa gói"
        description="Không thể khôi phục."
        confirmLabel="Xóa"
        onCancel={onCancel}
        onConfirm={vi.fn()}
      />,
    );
    await userEvent.click(screen.getByRole("button", { name: "Hủy" }));
    expect(onCancel).toHaveBeenCalledTimes(1);
  });

  it("gọi onConfirm khi nhấn nút xác nhận (không requireReason)", async () => {
    const onConfirm = vi.fn();
    render(
      <ConfirmDialog
        open
        title="Hoàn thành"
        description="Đánh dấu hoàn thành lịch hẹn?"
        confirmLabel="Hoàn thành"
        onCancel={vi.fn()}
        onConfirm={onConfirm}
      />,
    );
    await userEvent.click(screen.getByRole("button", { name: "Hoàn thành" }));
    expect(onConfirm).toHaveBeenCalledWith(undefined);
  });

  it("nút xác nhận bị disabled khi requireReason và chưa nhập đủ 10 ký tự", async () => {
    const onConfirm = vi.fn();
    render(
      <ConfirmDialog
        open
        title="Hủy lịch hẹn"
        description="Vui lòng cho biết lý do."
        confirmLabel="Xác nhận hủy"
        requireReason
        onCancel={vi.fn()}
        onConfirm={onConfirm}
      />,
    );
    const confirmBtn = screen.getByRole("button", { name: "Xác nhận hủy" });
    expect(confirmBtn).toBeDisabled();

    // Nhập 9 ký tự — vẫn disabled
    await userEvent.type(screen.getByRole("textbox"), "Lý do ngắ");
    expect(confirmBtn).toBeDisabled();
  });

  it("nút xác nhận enabled khi requireReason và nhập >= 10 ký tự, gọi onConfirm kèm lý do", async () => {
    const onConfirm = vi.fn();
    render(
      <ConfirmDialog
        open
        title="Hủy lịch hẹn"
        description="Vui lòng cho biết lý do."
        confirmLabel="Xác nhận hủy"
        requireReason
        onCancel={vi.fn()}
        onConfirm={onConfirm}
      />,
    );
    const textarea = screen.getByRole("textbox");
    const confirmBtn = screen.getByRole("button", { name: "Xác nhận hủy" });

    await userEvent.type(textarea, "Tôi cần thay đổi lịch trình đột xuất");
    expect(confirmBtn).not.toBeDisabled();

    await userEvent.click(confirmBtn);
    expect(onConfirm).toHaveBeenCalledWith(
      "Tôi cần thay đổi lịch trình đột xuất",
    );
  });

  it("nút xác nhận bị disabled với requireText cho đến khi nhập đúng chuỗi", async () => {
    const onConfirm = vi.fn();
    const targetText = "DELETE";
    render(
      <ConfirmDialog
        open
        title="Lưu ý"
        description={`Gõ ${targetText} để xác nhận`}
        confirmLabel="Xóa"
        requireText={targetText}
        onCancel={vi.fn()}
        onConfirm={onConfirm}
      />,
    );
    const input = screen.getByRole("textbox");
    const confirmBtn = screen.getByRole("button", { name: "Xóa" });

    expect(confirmBtn).toBeDisabled();
    await userEvent.type(input, "DELET");
    expect(confirmBtn).toBeDisabled();
    await userEvent.type(input, "E");
    expect(confirmBtn).not.toBeDisabled();
    await userEvent.click(confirmBtn);
    expect(onConfirm).toHaveBeenCalled();
  });
});
