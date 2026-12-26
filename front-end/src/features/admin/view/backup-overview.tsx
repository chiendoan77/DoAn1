import type { AdminBackupsViewModel } from "../view-model/use-backups";
import { formatDateTime } from "@/shared/lib/format";
import styles from "./backups-page.module.css";

type Props = {
  model: Pick<
    AdminBackupsViewModel,
    "status" | "binlogs" | "drill" | "recentWarnings"
  >;
};

export function BackupOverview({ model }: Props) {
  const { status, binlogs, drill, recentWarnings } = model;
  return (
    <div className={styles.tabPanel} role="tabpanel">
      <div className={styles.summaryGrid}>
        <article className={styles.summaryCard}>
          <h2>Full backup gần nhất</h2>
          <p>
            {status?.lastFullBackup?.createdAt
              ? formatDateTime(status.lastFullBackup.createdAt)
              : "Chưa có"}
          </p>
        </article>
        <article className={styles.summaryCard}>
          <h2>Binlog đã archive</h2>
          <p>{binlogs.length} file</p>
        </article>
        <article className={styles.summaryCard}>
          <h2>Lần diễn tập gần nhất</h2>
          <p>
            {drill.status === "NONE"
              ? "Chưa có"
              : `${drill.status} · ${drill.finishedAt ? formatDateTime(drill.finishedAt) : ""}`}
          </p>
        </article>
        <article className={styles.summaryCard}>
          <h2>Trạng thái dịch vụ</h2>
          <p>
            {status?.operationStatus === "RUNNING" ? "Đang xử lý" : "Sẵn sàng"}
          </p>
        </article>
      </div>
      <section className={styles.warningCard}>
        <h2>Cảnh báo cần chú ý</h2>
        {recentWarnings.length ? (
          recentWarnings.map((entry) => <p key={entry.seq}>{entry.message}</p>)
        ) : (
          <p>Không có cảnh báo mới.</p>
        )}
      </section>
    </div>
  );
}
