import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";

const { apiRequest, success } = vi.hoisted(() => ({
  apiRequest: vi.fn(),
  success: vi.fn(),
}));
vi.mock("@/lib/api", () => ({ apiRequest }));
vi.mock("next/navigation", () => {
  const router = { replace: vi.fn() };
  return { useRouter: () => router };
});
vi.mock("@/shared/components/site-header", () => ({
  SiteHeader: () => <header />,
}));
vi.mock("@/shared/ui/toast", () => ({ useToast: () => ({ success }) }));

import { AdminBackupsPage } from "./backups-page";

describe("Admin database backups", () => {
  beforeEach(() => {
    apiRequest.mockReset();
    success.mockReset();
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "me") return { role: "ADMIN" };
      if (path === "admin/backups")
        return {
          content: [
            {
              schemaVersion: 1,
              backupId: "doan1-full-20261209T120000Z",
              createdAt: "2026-12-09T12:00:00Z",
              sha256: "abc",
              sizeBytes: 1024,
              databases: ["doan1_identity"],
              binlogStartFile: "doan1-bin.000001",
              binlogStartPosition: 4,
            },
          ],
        };
      if (path === "admin/backups/status") return {};
      if (path === "admin/backups/binlogs")
        return {
          content: [
            {
              file: "doan1-bin.000001",
              sizeBytes: 1024,
              lastModified: "2026-12-09T13:00:00Z",
            },
          ],
        };
      if (path === "admin/backups/drill/latest")
        return { status: "NONE", steps: [] };
      if (path?.startsWith("admin/backups/logs?after=")) {
        return {
          entries: [
            {
              seq: 1,
              timestamp: "2026-12-09T12:00:00Z",
              level: "OK",
              source: "BACKUP",
              message: "Đã sao lưu",
            },
          ],
          lastSeq: 1,
          bufferStartSeq: 1,
        };
      }
      if (path === "admin/backups/compare") {
        return {
          tables: [
            {
              name: "users",
              primaryRows: 2,
              recoveryRows: 3,
              checksumEqual: false,
              status: "DIFFERENT",
              missingInPrimary: [
                {
                  key: "1",
                  row: { password: "***", email: "deleted@example.com" },
                },
              ],
              addedInPrimary: [{ key: "2" }],
              changed: [{ key: "3", columns: ["email"] }],
              truncated: false,
            },
          ],
        };
      }
      return undefined;
    });
  });

  it("renders backup tabs and the terminal log", async () => {
    render(<AdminBackupsPage />);
    expect(
      await screen.findByRole("tab", { name: "Tổng quan" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("tab", { name: "Bản sao lưu" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: "Diễn tập" })).toBeInTheDocument();
    expect(
      screen.getByRole("tab", { name: "Khôi phục PITR" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("tab", { name: "So sánh dữ liệu" }),
    ).toBeInTheDocument();
    expect(await screen.findByRole("log")).toBeInTheDocument();
  });

  it("retains the backup filter and log when switching panels", async () => {
    render(<AdminBackupsPage />);
    fireEvent.click(screen.getByRole("tab", { name: "Bản sao lưu" }));
    expect(
      await screen.findByText("doan1-full-20261209T120000Z"),
    ).toBeInTheDocument();
    const search = screen.getByRole("searchbox", {
      name: "Tìm bản Full Backup",
    });
    fireEvent.change(search, { target: { value: "other" } });
    expect(
      screen.queryByText("doan1-full-20261209T120000Z"),
    ).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("tab", { name: "Tổng quan" }));
    fireEvent.click(screen.getByRole("tab", { name: "Bản sao lưu" }));
    expect(screen.getByRole("searchbox")).toHaveValue("other");
    expect(screen.getByRole("log")).toHaveTextContent("Đã sao lưu");
  });

  it("submits the selected backup and local restore time to the recovery instance", async () => {
    render(<AdminBackupsPage />);
    fireEvent.click(await screen.findByRole("tab", { name: "Khôi phục PITR" }));
    fireEvent.change(screen.getByLabelText("Full Backup"), {
      target: { value: "doan1-full-20261209T120000Z" },
    });

    const targetTime = new Date("2026-12-09T12:30:00Z");
    targetTime.setMinutes(
      targetTime.getMinutes() - targetTime.getTimezoneOffset(),
    );
    const localDateTime = targetTime.toISOString().slice(0, 19);
    fireEvent.change(screen.getByLabelText("Thời điểm cần khôi phục"), {
      target: { value: localDateTime },
    });
    fireEvent.click(
      screen.getByRole("button", { name: "Khôi phục tới thời điểm đã chọn" }),
    );

    fireEvent.change(screen.getByLabelText(/Gõ lại KHOI PHUC/), {
      target: { value: "KHOI PHUC" },
    });
    fireEvent.click(
      screen.getByRole("button", { name: "Khôi phục vào recovery" }),
    );
    await waitFor(() => {
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/backups/restore",
        expect.objectContaining({
          method: "POST",
          body: JSON.stringify({
            backupId: "doan1-full-20261209T120000Z",
            targetTime: new Date(localDateTime).toISOString(),
            target: "recovery",
            confirmed: true,
          }),
        }),
      );
    });
  });

  it("sends backup and drill actions and masks compare values", async () => {
    render(<AdminBackupsPage />);
    fireEvent.click(await screen.findByRole("tab", { name: "Bản sao lưu" }));
    fireEvent.click(screen.getByRole("button", { name: "Chạy backup ngay" }));
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/backups",
        expect.objectContaining({ method: "POST" }),
      ),
    );

    fireEvent.click(screen.getByRole("tab", { name: "Diễn tập" }));
    fireEvent.click(screen.getByRole("button", { name: "Bắt đầu diễn tập" }));
    const drillConfirmButtons = await screen.findAllByRole("button", {
      name: "Bắt đầu diễn tập",
    });
    fireEvent.click(drillConfirmButtons[drillConfirmButtons.length - 1]);
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/backups/drill",
        expect.objectContaining({ method: "POST" }),
      ),
    );

    fireEvent.click(screen.getByRole("tab", { name: "So sánh dữ liệu" }));
    fireEvent.click(screen.getByRole("button", { name: "So sánh" }));
    expect(await screen.findByText("users")).toBeInTheDocument();
    expect(screen.getByText(/password/)).toHaveTextContent("***");
  });
});
