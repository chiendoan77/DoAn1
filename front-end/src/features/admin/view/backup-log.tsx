import type { AdminBackupsViewModel } from "../view-model/use-backups";
import styles from "./backups-page.module.css";

type Props = {
  model: Pick<
    AdminBackupsViewModel,
    "logs" | "logConnected" | "logPaused" | "setLogPaused" | "setLogs"
  >;
};

export function BackupLog({ model }: Props) {
  const { logs, logConnected, logPaused, setLogPaused, setLogs } = model;
  return (
    <aside className={styles.terminalPanel} aria-label="Khung nhật ký sao lưu">
      <div className={styles.terminalHeader}>
        <div>
          <strong>Nhật ký</strong>
          <span
            className={
              logConnected ? styles.statusConnected : styles.statusDisconnected
            }
            role="img"
            aria-label={
              logConnected ? "Đã kết nối nhật ký" : "Chưa kết nối nhật ký"
            }
          />
        </div>
        <div className={styles.terminalActions}>
          <button type="button" onClick={() => setLogPaused((value) => !value)}>
            {logPaused ? "Tiếp tục cuộn" : "Tạm dừng cuộn"}
          </button>
          <button type="button" onClick={() => setLogs([])}>
            Xóa màn hình
          </button>
        </div>
      </div>
      <div className={styles.terminalLog} role="log" aria-live="polite">
        {logs.length ? (
          logs.map((entry) => {
            const levelClass =
              entry.level === "OK"
                ? styles.logOk
                : entry.level === "FAIL"
                  ? styles.logFail
                  : entry.level === "WARN"
                    ? styles.logWarn
                    : styles.logInfo;
            const time = new Date(entry.timestamp).toLocaleTimeString("vi-VN", {
              hour: "2-digit",
              minute: "2-digit",
              second: "2-digit",
              hour12: false,
            });
            return (
              <div key={entry.seq} className={levelClass}>
                [{time}] {entry.level.padEnd(4)} {entry.source.padEnd(7)}{" "}
                {entry.message}
              </div>
            );
          })
        ) : (
          <div className={styles.logInfo}>Chưa có nhật ký.</div>
        )}
      </div>
    </aside>
  );
}
