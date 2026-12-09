import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";

const { apiRequest, success } = vi.hoisted(() => ({ apiRequest: vi.fn(), success: vi.fn() }));
vi.mock("@/lib/api", () => ({ apiRequest }));
vi.mock("next/navigation", () => ({ useRouter: () => ({ replace: vi.fn() }) }));
vi.mock("@/shared/components/site-header", () => ({ SiteHeader: () => <header /> }));
vi.mock("@/shared/ui/toast", () => ({ useToast: () => ({ success }) }));

import { AdminBackupsPage } from "../features/admin/backups-page";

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
});
