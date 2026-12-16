import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";

const { apiRequest, success } = vi.hoisted(() => ({ apiRequest: vi.fn(), success: vi.fn() }));
vi.mock("@/lib/api", () => ({ apiRequest }));
vi.mock("next/navigation", () => ({ useRouter: () => ({ replace: vi.fn() }) }));
vi.mock("@/shared/components/site-header", () => ({ SiteHeader: () => <header /> }));
vi.mock("@/shared/ui/toast", () => ({ useToast: () => ({ success }) }));

import { AdminBackupsPage } from "./backups-page";

describe("Admin database backups", () => {
  beforeEach(() => {
    apiRequest.mockReset();
    success.mockReset();
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "ADMIN" };
      if (path === "admin/backups") return {
        content: [{
          backupId: "doan1-full-20261209T120000Z",
          createdAt: "2026-12-09T12:00:00Z",
          sha256: "abc",
          sizeBytes: 1024,
        }],
      };
      if (path === "admin/backups/status") return {};
      if (path === "admin/backups/binlogs") return { content: [] };
      if (path === "admin/backups/restore/preview") return {
        previewId: "preview-1",
        backupId: "doan1-full-20261209T120000Z",
        targetTime: "2026-12-09T12:30:00Z",
        database: "doan1_booking",
        createdAt: "2026-12-09T12:35:00Z",
        primaryExists: true,
        recoveryExists: true,
        tables: [{ tableName: "bookings", primaryRows: 4, recoveryRows: 3 }],
        primaryTotalRows: 4,
        recoveryTotalRows: 3,
      };
      return undefined;
    });
  });

  it("shows backups and sends an explicit recovery restore request", async () => {
    render(<AdminBackupsPage />);
    expect((await screen.findAllByText("doan1-full-20261209T120000Z")).length).toBeGreaterThan(0);
    const search = screen.getByRole("searchbox", { name: "Tìm bản Full Backup" });
    fireEvent.change(search, { target: { value: "not-a-backup" } });
    expect(screen.queryByRole("table")).not.toBeInTheDocument();
    fireEvent.change(search, { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Full Backup"), {
      target: { value: "doan1-full-20261209T120000Z" },
    });
    fireEvent.change(screen.getByLabelText("Thời điểm khôi phục"), {
      target: { value: "2026-12-09T11:59" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Xác nhận khôi phục PITR" }));
    fireEvent.click(await screen.findByRole("button", { name: "Khôi phục trên recovery" }));
    await waitFor(() => expect(apiRequest).toHaveBeenCalledWith("admin/backups/restore", expect.objectContaining({
      method: "POST",
      body: expect.stringContaining('"target":"recovery"'),
    })));
  });

  it("previews one schema and requires write-pause and exact-name confirmation before primary restore", async () => {
    render(<AdminBackupsPage />);
    await screen.findAllByText("doan1-full-20261209T120000Z");
    fireEvent.change(screen.getByLabelText("Full Backup"), {
      target: { value: "doan1-full-20261209T120000Z" },
    });
    fireEvent.change(screen.getByLabelText("Thời điểm khôi phục"), {
      target: { value: "2026-12-09T12:30" },
    });

    fireEvent.click(screen.getByRole("button", { name: "Xem trước số dòng" }));
    expect(await screen.findByText("bookings")).toBeInTheDocument();
    expect(screen.getByText("4")).toBeInTheDocument();
    expect(screen.getByText("3")).toBeInTheDocument();
    expect(apiRequest).toHaveBeenCalledWith(
      "admin/backups/restore/preview",
      expect.objectContaining({ method: "POST" }),
    );

    fireEvent.click(screen.getByRole("checkbox", {
      name: /Tôi đã dừng các ứng dụng ghi vào MySQL chính/,
    }));
    fireEvent.change(screen.getByLabelText("Nhập lại tên schema để xác nhận ghi đè"), {
      target: { value: "doan1_booking" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Ghi đè schema trên MySQL chính" }));
    fireEvent.click(await screen.findByRole("button", { name: "Ghi đè doan1_booking" }));

    await waitFor(() => {
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/backups/restore/primary",
        expect.objectContaining({
          method: "POST",
          body: expect.stringContaining('"writesPaused":true'),
        }),
      );
    });
  });
});
