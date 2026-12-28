import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
} from "@testing-library/react";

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

class TestSocket {
  static current: TestSocket;
  onmessage?: (event: { data: string }) => void;
  onclose?: () => void;
  constructor() {
    TestSocket.current = this;
    queueMicrotask(async () => {
      const fixture = apiRequest.getMockImplementation()!;
      const status = await fixture("admin/backups/status");
      const logs = await fixture("admin/backups/logs?after=0");
      this.emit({ type: "snapshot", status, ...logs });
    });
  }
  emit(frame: unknown) {
    this.onmessage?.({ data: JSON.stringify(frame) });
  }
  close() {
    this.onclose?.();
  }
}

async function pushStatus() {
  await act(async () => {
    const status = await apiRequest.getMockImplementation()!(
      "admin/backups/status",
    );
    TestSocket.current.emit({ type: "status", status });
  });
}

describe("Admin database backups", () => {
  afterEach(() => vi.unstubAllGlobals());
  beforeEach(() => {
    vi.stubGlobal("WebSocket", TestSocket);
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
      if (path === "admin/backups/status")
        return {
          binlogHealth: "IDLE",
          stateAvailable: true,
          scanConfirmed: true,
          fullBackupAgeSeconds: 42,
          tempFreeBytes: 10485760,
          lastVerifiedCommitAt: "2026-12-09T12:40:00.120Z",
        };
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
      if (path === "admin/backups/drill")
        return { jobId: "job-1", status: "RUNNING" };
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
          schema: "doan1_identity",
          complete: true,
          consistency: "OBSERVED_STABLE",
          requestedTableCount: 1,
          comparedTableCount: 1,
          unprocessedTables: [],
          tables: [
            {
              name: "users",
              primaryRows: 2,
              recoveryRows: 52,
              checksumEqual: false,
              status: "DIFFERENT",
              missingCount: 51,
              addedCount: 1,
              changedCount: 1,
              missingInPrimary: [
                {
                  key: "1",
                  row: { password: "***", email: "***" },
                },
              ],
              addedInPrimary: [{ key: "2" }],
              changed: [{ key: "3", columns: ["email"] }],
              truncated: true,
            },
          ],
        };
      }
      return undefined;
    });
  });

  it("refreshes lists when a scheduled full backup or binlog upload changes the status", async () => {
    const base = apiRequest.getMockImplementation()!;
    let cycle = 0;
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "admin/backups/status")
        return {
          ...(await base(path)),
          lastFullBackup: { backupId: cycle > 0 ? "new" : "old" },
          lastBinlogUploadAt: cycle > 1 ? "2026-12-27T01:00:00Z" : undefined,
        };
      return base(path);
    });
    await act(async () => {
      render(<AdminBackupsPage />);
    });
    for (cycle = 1; cycle <= 2; cycle++) {
      await pushStatus();
      expect(
        apiRequest.mock.calls.filter((call) => call[0] === "admin/backups"),
      ).toHaveLength(cycle + 1);
      expect(
        apiRequest.mock.calls.filter(
          (call) => call[0] === "admin/backups/binlogs",
        ),
      ).toHaveLength(cycle + 1);
    }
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
    await screen.findByLabelText("Đã kết nối nhật ký");
    fireEvent.click(await screen.findByRole("tab", { name: "Bản sao lưu" }));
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

  it.each([
    [{ binlogHealth: "GAP", missingBinlogs: ["2..3"] }, /Thiếu binlog 2\.\.3/],
    [{ binlogHealth: "STALE" }, /Đã quá hai chu kỳ quét/],
    [
      {
        binlogHealth: "ERROR",
        lastBinlogArchiveError: "SOURCE_HISTORY_UNCERTAIN",
      },
      /Giữ kho cũ chỉ đọc/,
    ],
    [{ binlogHealth: "UNKNOWN" }, /Chưa xác định được độ trễ/],
  ] as const)(
    "blocks PITR while the archive cannot be verified %o",
    async (state, warning) => {
      const base = apiRequest.getMockImplementation()!;
      apiRequest.mockImplementation(async (path: string) =>
        path === "admin/backups/status"
          ? { ...state, lastVerifiedCommitAt: "2026-12-09T12:40:00Z" }
          : base(path),
      );
      render(<AdminBackupsPage />);
      fireEvent.click(
        await screen.findByRole("tab", { name: "Khôi phục PITR" }),
      );
      fireEvent.change(screen.getByLabelText("Full Backup"), {
        target: { value: "doan1-full-20261209T120000Z" },
      });
      expect(await screen.findByText(warning)).toBeInTheDocument();
      expect(screen.getByLabelText("Thời điểm cần khôi phục")).toBeDisabled();
      expect(
        screen.getByRole("button", { name: "Khôi phục tới thời điểm đã chọn" }),
      ).toBeDisabled();
    },
  );

  it("prepares without a start file, confirms and reloads the verified interval after the job", async () => {
    const base = apiRequest.getMockImplementation()!;
    let accepted = false;
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "admin/backups/binlogs/prepare") {
        accepted = true;
        return { jobId: "prep", status: "RUNNING" };
      }
      if (path === "admin/backups/status")
        return accepted
          ? {
              operationId: "prep",
              operationStatus: "SUCCEEDED",
              binlogHealth: "IDLE",
              lastVerifiedCommitAt: "2026-12-09T12:40:00.120Z",
            }
          : { binlogHealth: "PENDING", unarchivedAgeSeconds: 80 };
      if (path === "admin/backups/binlogs" && !accepted) return { content: [] };
      return base(path);
    });
    render(<AdminBackupsPage />);
    await screen.findByLabelText("Đã kết nối nhật ký");
    fireEvent.click(await screen.findByRole("tab", { name: "Khôi phục PITR" }));
    fireEvent.change(screen.getByLabelText("Full Backup"), {
      target: { value: "doan1-full-20261209T120000Z" },
    });
    expect(screen.getByText(/đã chờ 80 giây/)).toBeInTheDocument();
    expect(screen.getByLabelText("Thời điểm cần khôi phục")).toBeDisabled();
    fireEvent.click(screen.getByRole("button", { name: "Chuẩn bị binlog" }));
    expect(accepted).toBe(false);
    fireEvent.change(screen.getByLabelText(/Gõ lại BINLOG/), {
      target: { value: "BINLOG" },
    });
    fireEvent.click(
      screen.getByRole("button", { name: "Chuyển và lưu binlog" }),
    );
    expect(apiRequest).toHaveBeenCalledWith("admin/backups/binlogs/prepare", {
      method: "POST",
      body: JSON.stringify({ confirmed: true }),
    });
    expect(
      await screen.findByText(/Đang chuẩn bị và xác minh/),
    ).toBeInTheDocument();
    await pushStatus();
    await waitFor(
      () =>
        expect(screen.getByLabelText("Thời điểm cần khôi phục")).toBeEnabled(),
      { timeout: 3500 },
    );
    const target = new Date("2026-12-09T12:39:59Z");
    target.setMinutes(target.getMinutes() - target.getTimezoneOffset());
    expect(screen.getByLabelText("Thời điểm cần khôi phục")).toHaveAttribute(
      "max",
      target.toISOString().slice(0, 19),
    );
  });

  it("submits the selected backup and local restore time to the recovery instance", async () => {
    const fallback = apiRequest.getMockImplementation()!;
    let posted = false;
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "admin/backups/restore") {
        posted = true;
        return { jobId: "r1", status: "RUNNING" };
      }
      if (posted && path === "admin/backups/status")
        return {
          ...(await fallback(path)),
          operation: "restore_recovery",
          operationStatus: "FAILED",
          operationId: "r1",
          lastRestoreError: "R2 timeout",
          operationError: "Không thể nạp bản sao.",
        };
      return fallback(path);
    });
    render(<AdminBackupsPage />);
    await screen.findByLabelText("Đã kết nối nhật ký");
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
    await pushStatus();
    expect(
      await screen.findByText(/Không thể nạp bản sao/, {}, { timeout: 3000 }),
    ).toBeInTheDocument();
    expect(
      screen.getByText(/Lần khôi phục PITR gần nhất thất bại/),
    ).toBeInTheDocument();
    expect(success).not.toHaveBeenCalled();
  });

  it("tracks acceptance, failure and successful retry across tabs and refreshes lists", async () => {
    let job = 0;
    const base = apiRequest.getMockImplementation()!;
    apiRequest.mockImplementation(async (path: string, init?: RequestInit) => {
      if (path === "admin/backups" && init?.method === "POST")
        return { jobId: String(++job), status: "RUNNING" };
      if (job && path === "admin/backups/status")
        return {
          ...(await base(path)),
          operationId: String(job),
          operation: "full_backup",
          operationStatus: job === 1 ? "FAILED" : "SUCCEEDED",
          operationError: job === 1 ? "Đã ngắt tác vụ." : null,
          lastFullBackupError: job === 1 ? "sensitive storage detail" : null,
        };
      if (job === 2 && path === "admin/backups")
        return {
          content: [
            {
              ...(await base(path)).content[0],
              backupId: "new-verified-backup",
            },
          ],
        };
      return base(path);
    });
    render(<AdminBackupsPage />);
    expect(await screen.findByText("Sẵn sàng")).toBeInTheDocument();
    const tab = (name: string) =>
      fireEvent.click(screen.getByRole("tab", { name }));
    tab("Bản sao lưu");
    fireEvent.click(screen.getByRole("button", { name: "Chạy backup ngay" }));
    expect(
      await screen.findByText(/Đã tiếp nhận Full Backup · 1/),
    ).toBeInTheDocument();
    expect(success).not.toHaveBeenCalled();
    tab("Tổng quan");
    expect(screen.queryByText("Sẵn sàng")).not.toBeInTheDocument();
    await pushStatus();
    expect(
      await screen.findByText(/Đã ngắt tác vụ/, {}, { timeout: 3000 }),
    ).toBeInTheDocument();
    expect(
      screen.getByText(/Lần tạo Full Backup gần nhất thất bại/),
    ).toBeInTheDocument();
    expect(
      screen.queryByText(/sensitive storage detail/),
    ).not.toBeInTheDocument();
    tab("Bản sao lưu");
    fireEvent.click(screen.getByRole("button", { name: "Chạy backup ngay" }));
    await screen.findByText(/Đã tiếp nhận Full Backup · 2/);
    await pushStatus();
    expect(
      await screen.findByText("new-verified-backup", {}, { timeout: 3000 }),
    ).toBeInTheDocument();
    expect(
      apiRequest.mock.calls.filter(
        (call) => call[0] === "admin/backups/binlogs",
      ),
    ).toHaveLength(3);
    tab("Tổng quan");
    expect(await screen.findByText("Sẵn sàng")).toBeInTheDocument();
  });

  it("handles completion delivered before the HTTP acceptance response", async () => {
    const base = apiRequest.getMockImplementation()!;
    apiRequest.mockImplementation(async (path: string, init?: RequestInit) => {
      if (path === "admin/backups" && init?.method === "POST") {
        TestSocket.current.emit({
          type: "status",
          status: {
            ...(await base("admin/backups/status")),
            operation: "full_backup",
            operationId: "fast",
            operationStatus: "SUCCEEDED",
          },
        });
        return { jobId: "fast", status: "RUNNING" };
      }
      return base(path);
    });
    render(<AdminBackupsPage />);
    await screen.findByText("Sẵn sàng");
    fireEvent.click(screen.getByRole("tab", { name: "Bản sao lưu" }));
    const run = screen.getByRole("button", { name: "Chạy backup ngay" });
    fireEvent.click(run);
    await screen.findByText(/Full Backup đã hoàn tất · fast/);
    await waitFor(() => expect(run).toBeEnabled());
    expect(
      apiRequest.mock.calls.filter(
        ([path]) => path === "admin/backups/binlogs",
      ),
    ).toHaveLength(2);
  });

  it("does not attribute a replacement job's success to the submitted job", async () => {
    const base = apiRequest.getMockImplementation()!;
    let accepted = false;
    apiRequest.mockImplementation(async (path: string, init?: RequestInit) => {
      if (path === "admin/backups" && init?.method === "POST") {
        accepted = true;
        return { jobId: "original", status: "RUNNING" };
      }
      if (accepted && path === "admin/backups/status")
        return {
          ...(await base(path)),
          operationId: "other",
          operationStatus: "SUCCEEDED",
        };
      return base(path);
    });
    render(<AdminBackupsPage />);
    await screen.findByLabelText("Đã kết nối nhật ký");
    fireEvent.click(await screen.findByRole("tab", { name: "Bản sao lưu" }));
    fireEvent.click(screen.getByRole("button", { name: "Chạy backup ngay" }));
    await screen.findByText(/Đã tiếp nhận Full Backup · original/);
    await pushStatus();
    expect(
      await screen.findByText(
        /Chưa xác nhận được kết quả Full Backup · original/,
        {},
        { timeout: 3000 },
      ),
    ).toBeInTheDocument();
    expect(screen.queryByText(/đã hoàn tất/)).not.toBeInTheDocument();
  });

  it.each([
    [{ scanConfirmed: false }, /sau khi khởi động/],
    [{ r2Warnings: ["R2_IMAGE_BUCKET_CONFLICT"] }, /trùng kho ảnh/],
    [
      { r2Warnings: ["R2_RESTORE_KEY_NOT_SEPARATE"] },
      /Chưa tách khóa phục hồi/,
    ],
    [{ stateAvailable: false }, /Chưa có dữ liệu trạng thái/],
    [{ missingBinlogs: ["12..15"] }, /Thiếu binlog 12\.\.15/],
    [{ fullBackupOverdue: true }, /quá hai chu kỳ/],
    [{ lastRestoreError: "offline" }, /Khôi phục PITR thất bại/],
    [
      {
        operationId: "pending",
        operationStatus: "RUNNING",
        operationDurationMs: 7201000,
      },
      /7201 giây/,
    ],
  ] as const)(
    "does not show ready with unsafe state %o",
    async (state, warning) => {
      const base = apiRequest.getMockImplementation()!;
      apiRequest.mockImplementation(async (path: string) =>
        path === "admin/backups/status"
          ? { ...(await base(path)), ...state }
          : base(path),
      );
      render(<AdminBackupsPage />);
      expect(await screen.findByText(warning)).toBeInTheDocument();
      expect(screen.queryByText("Sẵn sàng")).not.toBeInTheDocument();
    },
  );

  it("recovers from a disconnected socket without losing the tracked id", async () => {
    const base = apiRequest.getMockImplementation()!;
    let accepted = false;
    apiRequest.mockImplementation(async (path: string, init?: RequestInit) => {
      if (path === "admin/backups" && init?.method === "POST") {
        accepted = true;
        return { jobId: "reconnect", status: "RUNNING" };
      }
      if (accepted && path === "admin/backups/status") {
        return {
          ...(await base(path)),
          operationId: "reconnect",
          operationStatus: "SUCCEEDED",
        };
      }
      return base(path);
    });
    render(<AdminBackupsPage />);
    await screen.findByLabelText("Đã kết nối nhật ký");
    fireEvent.click(await screen.findByRole("tab", { name: "Bản sao lưu" }));
    fireEvent.click(screen.getByRole("button", { name: "Chạy backup ngay" }));
    fireEvent.click(screen.getByRole("tab", { name: "Tổng quan" }));
    await screen.findByText(/Đã tiếp nhận Full Backup · reconnect/);
    act(() => TestSocket.current.close());
    expect(screen.getByRole("log")).toHaveTextContent("Đã sao lưu");
    expect(
      screen.getByText(/Đã tiếp nhận Full Backup · reconnect/),
    ).toBeInTheDocument();
    expect(
      await screen.findByText(
        /Mất kết nối với trạng thái/,
        {},
        { timeout: 3000 },
      ),
    ).toBeInTheDocument();
    expect(screen.queryByText("Sẵn sàng")).not.toBeInTheDocument();
    expect(
      await screen.findByText(/đã hoàn tất · reconnect/, {}, { timeout: 3500 }),
    ).toBeInTheDocument();
    expect(
      screen.queryByText(/Mất kết nối với trạng thái/),
    ).not.toBeInTheDocument();
  });

  it("keeps the last status offline and refreshes only on a manual request", async () => {
    render(<AdminBackupsPage />);
    await screen.findByText("Sẵn sàng");
    act(() => TestSocket.current.close());
    expect(screen.queryByText("Sẵn sàng")).not.toBeInTheDocument();
    expect(screen.getByRole("log")).toHaveTextContent("Đã sao lưu");
    expect(screen.getByText("0 giờ 0 phút")).toBeInTheDocument();
    const fallback = apiRequest.getMockImplementation()!;
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "admin/backups/status")
        return { ...(await fallback(path)), fullBackupAgeSeconds: 5400 };
      if (path.startsWith("admin/backups/logs")) throw new Error("offline");
      return fallback(path);
    });
    fireEvent.click(screen.getByRole("button", { name: "Làm mới" }));
    await screen.findByText("1 giờ 30 phút");
    expect(screen.getByRole("log")).toHaveTextContent("Đã sao lưu");
    expect(screen.queryByText("Sẵn sàng")).not.toBeInTheDocument();
  });

  it("does not poll status or logs while the socket is connected", async () => {
    vi.useFakeTimers();
    try {
      await act(async () => {
        render(<AdminBackupsPage />);
      });
      await act(async () => {
        await vi.advanceTimersByTimeAsync(45_000);
      });
      expect(
        apiRequest.mock.calls.filter(
          ([path]) => path === "admin/backups/status",
        ),
      ).toHaveLength(1);
      expect(
        apiRequest.mock.calls.filter(([path]) =>
          path.startsWith("admin/backups/logs"),
        ),
      ).toHaveLength(0);
    } finally {
      vi.useRealTimers();
    }
  });

  it("sends backup and drill actions and masks compare values", async () => {
    const base = apiRequest.getMockImplementation()!;
    let job = "";
    apiRequest.mockImplementation(async (path: string, init?: RequestInit) => {
      if (path === "admin/backups" && init?.method === "POST") {
        job = "full";
        return { jobId: job, status: "RUNNING" };
      }
      if (path === "admin/backups/drill") {
        job = "job-1";
        return { jobId: job, status: "RUNNING" };
      }
      if (job && path === "admin/backups/status")
        return {
          ...(await base(path)),
          operationId: job,
          operationStatus: "SUCCEEDED",
          operation: job === "full" ? "full_backup" : "drill_restore",
        };
      if (job === "job-1" && path === "admin/backups/drill/latest")
        return {
          jobId: job,
          drillId: "run-1",
          status: "PASS",
          FULL_RESTORE: "PASS",
          PITR_REPLAY: "NOT_RUN",
          imported: true,
          verificationLevel: "SNAPSHOT_CONTENT",
          verifiedTables: 12,
        };
      return base(path);
    });
    render(<AdminBackupsPage />);
    await screen.findByLabelText("Đã kết nối nhật ký");
    fireEvent.click(await screen.findByRole("tab", { name: "Bản sao lưu" }));
    fireEvent.click(screen.getByRole("button", { name: "Chạy backup ngay" }));
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/backups",
        expect.objectContaining({ method: "POST" }),
      ),
    );

    await pushStatus();
    expect(
      await screen.findByText(/Full Backup đã hoàn tất/, {}, { timeout: 3000 }),
    ).toBeInTheDocument();
    fireEvent.click(screen.getByRole("tab", { name: "Diễn tập" }));
    fireEvent.change(
      screen.getByRole("combobox", { name: "Bản sao diễn tập" }),
      { target: { value: "doan1-full-20261209T120000Z" } },
    );
    fireEvent.click(screen.getByRole("button", { name: "Bắt đầu diễn tập" }));
    const drillConfirmButtons = await screen.findAllByRole("button", {
      name: "Bắt đầu diễn tập",
    });
    expect(drillConfirmButtons[drillConfirmButtons.length - 1]).toBeDisabled();
    fireEvent.change(screen.getByLabelText(/Gõ lại DIEN TAP/), {
      target: { value: "DIEN TAP" },
    });
    fireEvent.click(drillConfirmButtons[drillConfirmButtons.length - 1]);
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "admin/backups/drill",
        expect.objectContaining({
          method: "POST",
          body: JSON.stringify({
            backupId: "doan1-full-20261209T120000Z",
            confirmed: true,
          }),
        }),
      ),
    );

    await pushStatus();
    expect(
      await screen.findByText(/Mã kết quả · run-1/, {}, { timeout: 3000 }),
    ).toBeInTheDocument();
    expect(screen.getByText(/Mã tác vụ · job-1/)).toBeInTheDocument();
    expect(screen.getByText(/PITR · Chưa kiểm thử/)).toBeInTheDocument();
    expect(screen.getByText(/nội dung 12 bảng/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole("tab", { name: "So sánh dữ liệu" }));
    fireEvent.click(screen.getByRole("button", { name: "So sánh" }));
    expect(
      await screen.findByRole("button", { name: "users" }),
    ).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByText(/password/)).toHaveTextContent("***");
    expect(screen.getByText(/Đã đối chiếu đủ/)).toBeInTheDocument();
    expect(screen.getByText(/chỉ để tham khảo/)).toBeInTheDocument();
    expect(screen.getByText(/Thiếu ở primary \(51\)/)).toBeInTheDocument();
    expect(screen.getByText(/tối đa 50 dòng/)).toBeInTheDocument();
    fireEvent.change(screen.getByPlaceholderText("users, providers"), {
      target: { value: "items" },
    });
    expect(screen.queryByText(/Đã đối chiếu đủ/)).not.toBeInTheDocument();
  });

  it.each([
    [{ status: "PASS", drillId: "old" }, /Chưa đủ bằng chứng/],
    [
      {
        status: "FAIL",
        imported: true,
        failedStep: "VERIFY",
        mismatch: "CONTENT",
      },
      /Đã nạp nhưng chưa xác minh thành công/,
    ],
  ] as const)(
    "does not certify an unverified drill %o",
    async (result, message) => {
      const fallback = apiRequest.getMockImplementation()!;
      apiRequest.mockImplementation(async (path: string) =>
        path === "admin/backups/drill/latest" ? result : fallback(path),
      );
      render(<AdminBackupsPage />);
      fireEvent.click(await screen.findByRole("tab", { name: "Diễn tập" }));
      expect(await screen.findByText(message)).toBeInTheDocument();
      expect(screen.queryByText("Full Restore · PASS")).not.toBeInTheDocument();
    },
  );

  it("shows missing schema and table, structural mismatch and timeout without claiming completion", async () => {
    render(<AdminBackupsPage />);
    fireEvent.click(
      await screen.findByRole("tab", { name: "So sánh dữ liệu" }),
    );
    apiRequest.mockResolvedValueOnce({
      schema: "doan1_identity",
      requestedTableCount: 3,
      comparedTableCount: 0,
      complete: false,
      reason: "TIMEOUT",
      consistency: "UNVERIFIED",
      missingIn: "RECOVERY",
      unprocessedTables: ["users", "events", "items"],
      tables: [
        { name: "users", status: "MISSING_TABLE", missingIn: "PRIMARY" },
        { name: "events", status: "STRUCTURE_DIFFERENT" },
        {
          name: "items",
          status: "SKIPPED",
          skippedReason: "Hết thời gian 60 giây.",
        },
      ],
    });
    fireEvent.click(screen.getByRole("button", { name: "So sánh" }));
    expect(await screen.findByText("Kết quả chưa đầy đủ")).toBeInTheDocument();
    expect(screen.getByText(/Thiếu schema ở recovery/)).toBeInTheDocument();
    expect(screen.getByText("Thiếu bảng ở primary")).toBeInTheDocument();
    expect(screen.getByText("Khác cấu trúc")).toBeInTheDocument();
    expect(screen.getByText(/users, events, items/)).toBeInTheDocument();
    expect(screen.getByText(/Đã hết thời gian/)).toBeInTheDocument();
    expect(screen.queryByText(/Đã đối chiếu đủ/)).not.toBeInTheDocument();
  });

  it("does not trust a complete flag when a table was skipped", async () => {
    render(<AdminBackupsPage />);
    fireEvent.click(
      await screen.findByRole("tab", { name: "So sánh dữ liệu" }),
    );
    apiRequest.mockResolvedValueOnce({
      schema: "doan1_identity",
      complete: true,
      consistency: "FROZEN",
      requestedTableCount: 1,
      comparedTableCount: 1,
      unprocessedTables: [],
      tables: [
        {
          name: "users",
          status: "SKIPPED",
          skippedReason: "Vượt giới hạn 200.000 dòng mỗi bảng.",
        },
      ],
    });
    fireEvent.click(screen.getByRole("button", { name: "So sánh" }));
    expect(await screen.findByText(/Vượt giới hạn/)).toBeInTheDocument();
    expect(screen.getByText("Kết quả chưa đầy đủ")).toBeInTheDocument();
    expect(screen.queryByText(/Đã đối chiếu đủ/)).not.toBeInTheDocument();
  });
});
