import {
  connectBackupSocket,
  type AdminCounts,
  type BackupListener,
} from "./backup-socket";
import type { BackupStatus } from "./backup-types";
import type { LogEntry } from "./backups";

// The Admin layout outlives the Backup page. Both subscribe to one connection per tab.
const backupListeners = new Set<BackupListener>();
const countListeners = new Set<() => void>();
const initial = { counts: null as AdminCounts | null, live: false };
let pending = initial;
let status: BackupStatus | undefined;
let entries: LogEntry[] = [];
let connected = false;
let stop: (() => void) | undefined;

function updateCounts(counts: AdminCounts | null) {
  pending = { counts: counts ?? pending.counts, live: counts !== null };
  countListeners.forEach((notify) => notify());
}

function start() {
  stop ??= connectBackupSocket({
    counts: updateCounts,
    connection(value) {
      connected = value;
      if (!value) updateCounts(null);
      backupListeners.forEach((listener) => listener.connection(value));
    },
    logs(update) {
      entries = update(entries);
      backupListeners.forEach((listener) => listener.logs(update));
    },
    status(value) {
      status = value;
      backupListeners.forEach((listener) => listener.status(value));
    },
  });
}

function release() {
  if (backupListeners.size || countListeners.size) return;
  stop?.();
  stop = undefined;
  entries = [];
  status = undefined;
  connected = false;
  pending = initial;
}

export function subscribeBackups(listener: BackupListener) {
  backupListeners.add(listener);
  if (status) {
    const snapshot = entries;
    listener.logs(() => snapshot);
    listener.status(status);
    listener.connection(connected);
  }
  start();
  return () => {
    backupListeners.delete(listener);
    release();
  };
}

export function subscribeAdminCounts(notify: () => void) {
  countListeners.add(notify);
  start();
  return () => {
    countListeners.delete(notify);
    release();
  };
}

export const getAdminCounts = () => pending;
export const getInitialCounts = () => initial;
