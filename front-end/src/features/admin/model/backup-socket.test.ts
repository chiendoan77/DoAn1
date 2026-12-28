import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { LogEntry } from "./backups";
import { connectBackupSocket, mergeLogs } from "./backup-socket";
import {
  getAdminCounts,
  subscribeAdminCounts,
  subscribeBackups,
} from "./admin-socket";

const line = (seq: number, message = String(seq)): LogEntry => ({
  seq,
  message,
  source: "BACKUP",
  level: "INFO",
  timestamp: "2026-12-28T00:00:00Z",
});

const sockets: FakeSocket[] = [];
class FakeSocket {
  onmessage?: (event: { data: string }) => void;
  onclose?: () => void;
  send = vi.fn();
  close = vi.fn(() => this.onclose?.());
  constructor(readonly url: URL) {
    sockets.push(this);
  }
  emit(data: object) {
    this.onmessage?.({ data: JSON.stringify(data) });
  }
  snapshot(...entries: LogEntry[]) {
    this.emit({
      type: "snapshot",
      entries,
      lastSeq: entries.at(-1)?.seq ?? 0,
      status: {},
    });
  }
}

describe("backup WebSocket", () => {
  let stop: () => void;
  let logs: LogEntry[];
  const connection = vi.fn();

  beforeEach(() => {
    vi.useFakeTimers();
    vi.stubGlobal("WebSocket", FakeSocket);
    sockets.length = 0;
    logs = [];
    connection.mockClear();
    stop = connectBackupSocket({
      connection,
      status: vi.fn(),
      logs: (update) => {
        logs = update(logs);
      },
    });
  });
  afterEach(() => {
    stop();
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });

  it("deduplicates replayed sequences and replaces the buffer after restart", () => {
    const first = sockets[0];
    expect(first.url.pathname).toBe("/api/admin/backups/ws");
    expect(first.url.search).toBe("");
    first.snapshot(line(1), line(2));
    first.close();
    expect(connection).toHaveBeenLastCalledWith(false);
    expect(logs).toEqual([line(1), line(2)]);
    vi.advanceTimersByTime(1000);
    sockets[1].snapshot(line(1), line(2), line(3));
    sockets[1].emit({ type: "log", entry: line(3, "x2") });
    first.emit({ type: "log", entry: line(4) });
    expect(logs).toEqual([line(1), line(2), line(3, "x2")]);
    sockets[1].close();
    vi.advanceTimersByTime(1000);
    sockets[2].snapshot(line(1, "restart"));
    expect(logs).toEqual([line(1, "restart")]);
    expect(connection).toHaveBeenLastCalledWith(true);
  });

  it("resumes from the last contiguous entry and resnapshots on reset", () => {
    const socket = sockets[0];
    socket.snapshot(line(1));
    socket.emit({ type: "log", entry: line(3) });
    expect(socket.send).toHaveBeenCalledWith(
      JSON.stringify({ type: "resume", lastSeq: 1 }),
    );
    socket.emit({ type: "resume", entries: [line(2), line(3)], lastSeq: 3 });
    expect(logs).toEqual([line(1), line(2), line(3)]);
    socket.emit({ type: "reset" });
    vi.advanceTimersByTime(1000);
    sockets[1].snapshot(line(999));
    expect(logs).toEqual([line(999)]);
  });

  it("detects a silent socket, backs off on failures and stops on disposal", () => {
    sockets[0].snapshot();
    vi.advanceTimersByTime(25_000);
    sockets[0].emit({ type: "heartbeat" });
    vi.advanceTimersByTime(59_999);
    expect(connection).toHaveBeenLastCalledWith(true);
    vi.advanceTimersByTime(1001);
    expect(connection).toHaveBeenLastCalledWith(false);
    sockets[1].close();
    vi.advanceTimersByTime(1999);
    expect(sockets).toHaveLength(2);
    vi.advanceTimersByTime(1);
    expect(sockets).toHaveLength(3);
    stop();
    vi.advanceTimersByTime(60_000);
    expect(sockets).toHaveLength(3);
  });

  it("bounds the merged log at the latest 500 lines", () => {
    const entries = Array.from({ length: 500 }, (_, i) => line(i + 1));
    expect(mergeLogs(entries, [line(501), line(500)])).toEqual([
      ...entries.slice(1),
      line(501),
    ]);
  });

  it("shares a socket, replays backup state and replaces stale counts without incrementing duplicates", () => {
    stop();
    sockets.length = 0;
    const release = subscribeAdminCounts(vi.fn());
    const first = sockets[0];
    first.snapshot(line(1));
    const counts = { providers: 1, categories: 2, packages: 3, bookings: 4 };
    first.emit({ type: "adminCounts", counts });
    first.emit({ type: "adminCounts", counts });
    const leave = subscribeBackups({
      connection,
      status: vi.fn(),
      logs: (update) => {
        logs = update(logs);
      },
    });
    try {
      expect(sockets).toHaveLength(1);
      expect(logs).toEqual([line(1)]);
      expect(getAdminCounts()).toEqual({ counts, live: true });
      first.emit({ type: "adminCountsUnavailable" });
      expect(getAdminCounts()).toEqual({ counts, live: false });
      expect(connection).toHaveBeenLastCalledWith(true);
      first.emit({ type: "adminCounts", counts });
      first.close();
      expect(getAdminCounts()).toEqual({ counts, live: false });
      vi.advanceTimersByTime(1000);
      sockets[1].snapshot();
      expect(getAdminCounts().live).toBe(false);
      sockets[1].emit({
        type: "adminCounts",
        counts: { ...counts, bookings: 0 },
      });
      expect(getAdminCounts()).toEqual({
        counts: { ...counts, bookings: 0 },
        live: true,
      });
      leave();
      expect(sockets[1].close).not.toHaveBeenCalled();
    } finally {
      leave();
      release();
    }
    expect(getAdminCounts()).toEqual({ counts: null, live: false });
    expect(sockets[1].close).toHaveBeenCalledOnce();
  });
});
