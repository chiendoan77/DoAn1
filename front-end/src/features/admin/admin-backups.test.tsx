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
      if (path === "admin/backups/drill/latest") return { status: "NONE", steps: [] };
      if (path?.startsWith("admin/backups/logs?after=")) {
        return {
          entries: [{
            seq: 1,
            timestamp: "2026-12-09T12:00:00Z",
            level: "OK",
            source: "BACKUP",
            message: "Đã sao lưu",
          }],
          lastSeq: 1,
          bufferStartSeq: 1,
        };
      }
      if (path === "admin/backups/compare") {
        return {
          tables: [{
            name: "users",
            primaryRows: 2,
            recoveryRows: 3,
            checksumEqual: false,
            status: "DIFFERENT",
            missingInPrimary: [{ key: "1", row: { password: "***", email: "deleted@example.com" } }],
            addedInPrimary: [{ key: "2" }],
            changed: [{ key: "3", columns: ["email"] }],
            truncated: false,
          }],
        };
      }
      return undefined;
    });
  });

  it("renders four backup tabs and the terminal log", async () => {
    render(<AdminBackupsPage />);
    expect(await screen.findByRole("tab", { name: "Tổng quan" })).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: "Bản sao lưu" })).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: "Diễn tập" })).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: "So sánh dữ liệu" })).toBeInTheDocument();
    expect(await screen.findByRole("log")).toBeInTheDocument();
  });

  it("sends backup and drill actions and masks compare values", async () => {
    render(<AdminBackupsPage />);
    fireEvent.click(await screen.findByRole("tab", { name: "Bản sao lưu" }));
    fireEvent.click(screen.getByRole("button", { name: "Chạy backup ngay" }));
    await waitFor(() => expect(apiRequest).toHaveBeenCalledWith("admin/backups", expect.objectContaining({ method: "POST" })));

    fireEvent.click(screen.getByRole("tab", { name: "Diễn tập" }));
    fireEvent.click(screen.getByRole("button", { name: "Bắt đầu diễn tập" }));
    const drillConfirmButtons = await screen.findAllByRole("button", { name: "Bắt đầu diễn tập" });
    fireEvent.click(drillConfirmButtons[drillConfirmButtons.length - 1]);
    await waitFor(() => expect(apiRequest).toHaveBeenCalledWith("admin/backups/drill", expect.objectContaining({ method: "POST" })));

    fireEvent.click(screen.getByRole("tab", { name: "So sánh dữ liệu" }));
    fireEvent.click(screen.getByRole("button", { name: "So sánh" }));
    expect(await screen.findByText("users")).toBeInTheDocument();
    expect(screen.getByText(/password/)).toHaveTextContent("***");
  });
});
