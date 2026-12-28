import type { BackupStatus } from "./backup-types";
import type { LogEntry } from "./backups";

export type AdminCounts = {
  providers: number;
  categories: number;
  packages: number;
  bookings: number;
};

type Frame =
  | {
      type: "snapshot";
      entries: LogEntry[];
      lastSeq: number;
      status: BackupStatus;
    }
  | { type: "status"; status: BackupStatus }
  | { type: "adminCounts"; counts: AdminCounts }
  | { type: "adminCountsUnavailable" }
  | { type: "log"; entry: LogEntry }
  | { type: "resume"; entries: LogEntry[]; lastSeq: number }
  | { type: "reset" | "heartbeat" };

export type BackupListener = {
  connection: (connected: boolean) => void;
  status: (status: BackupStatus) => void;
  logs: (update: (current: LogEntry[]) => LogEntry[]) => void;
};

export function mergeLogs(current: LogEntry[], entries: LogEntry[]) {
  const bySeq = new Map(current.map((entry) => [entry.seq, entry]));
  // The worker also replaces the last entry when it collapses repeated messages.
  for (const entry of entries) bySeq.set(entry.seq, entry);
  return [...bySeq.values()].sort((a, b) => a.seq - b.seq).slice(-500);
}

export function connectBackupSocket(
  listener: BackupListener & {
    counts?: (counts: AdminCounts | null) => void;
  },
) {
  const url = new URL("/api/admin/backups/ws", window.location.href);
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  let socket: WebSocket | undefined;
  let timer: ReturnType<typeof setTimeout>;
  let delay = 1000;
  let stopped = false;

  function retry() {
    if (stopped) return;
    clearTimeout(timer);
    const old = socket;
    socket = undefined;
    old?.close();
    listener.connection(false);
    timer = setTimeout(connect, delay);
    delay = Math.min(delay * 2, 30_000);
  }

  function connect() {
    if (stopped) return;
    let ws: WebSocket;
    try {
      ws = new WebSocket(url);
    } catch {
      retry();
      return;
    }
    socket = ws;
    let lastSeq: number | undefined;
    let resuming = false;
    timer = setTimeout(retry, 15_000);
    ws.onerror = ws.onclose = () => {
      if (socket === ws) retry();
    };
    ws.onmessage = (event) => {
      if (socket !== ws) return;
      try {
        const frame = JSON.parse(event.data) as Frame;
        clearTimeout(timer);
        // A silent half-open connection must not leave the dashboard marked ready.
        timer = setTimeout(retry, 60_000);
        if (frame.type === "snapshot") {
          lastSeq = frame.lastSeq;
          delay = 1000;
          const entries = mergeLogs([], frame.entries);
          listener.logs(() => entries);
          listener.status(frame.status);
          listener.connection(true);
        } else if (frame.type === "reset" || lastSeq === undefined) {
          retry();
        } else if (frame.type === "status") {
          listener.status(frame.status);
        } else if (frame.type === "adminCounts") {
          listener.counts?.(frame.counts);
        } else if (frame.type === "adminCountsUnavailable") {
          listener.counts?.(null);
        } else if (frame.type === "log" && !resuming) {
          if (frame.entry.seq > lastSeq + 1) {
            resuming = true;
            ws.send(JSON.stringify({ type: "resume", lastSeq }));
          } else if (frame.entry.seq >= lastSeq) {
            lastSeq = frame.entry.seq;
            listener.logs((current) => mergeLogs(current, [frame.entry]));
          }
        } else if (frame.type === "resume" && resuming) {
          resuming = false;
          lastSeq = frame.lastSeq;
          listener.logs((current) => mergeLogs(current, frame.entries));
        }
      } catch {
        retry();
      }
    };
  }

  connect();
  return () => {
    stopped = true;
    clearTimeout(timer);
    socket?.close();
    socket = undefined;
  };
}
