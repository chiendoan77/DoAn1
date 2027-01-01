import type { AdminBackupsViewModel } from "@/features/admin/view-model/use-backups";
import { formatDateTime } from "@/shared/utils/format";
import styles from "./backups-page.module.css";

type Props = {
  model: Pick<
    AdminBackupsViewModel,
    | "status"
    | "binlogs"
    | "drill"
    | "recentWarnings"
    | "incomplete"
    | "loading"
    | "tracked"
    | "unconfirmed"
    | "logConnected"
    | "error"
  >;
};

export function BackupOverview({ model }: Props) {
  const { status, binlogs, drill, recentWarnings } = model;
  const archiveWarning = Boolean(
    status?.missingBinlogs?.length ||
    status?.lastBinlogArchiveError ||
    !["IDLE", "PENDING"].includes(status?.binlogHealth ?? ""),
  );
  const issues = [
    status?.r2Warnings?.includes("R2_IMAGE_BUCKET_CONFLICT") &&
      "Đã chặn ghi backup vì trùng kho ảnh. Cần dùng bucket riêng tư cho backup.",
    status?.r2Warnings?.includes("R2_RESTORE_KEY_NOT_SEPARATE") &&
      "Chưa tách khóa phục hồi. Cần một cặp khóa chỉ đọc riêng cho bucket backup.",
    !model.logConnected && "Mất kết nối với nhật ký worker.",
    status?.stateAvailable === false &&
      "Chưa có dữ liệu trạng thái của worker.",
    status?.scanConfirmed === false &&
      "Chưa xác nhận lần quét binlog sau khi khởi động.",
    status?.lastFullBackupError && "Lần tạo Full Backup gần nhất thất bại.",
    status?.lastRestoreError &&
      "Khôi phục PITR thất bại. Kiểm tra mysql-recovery.",
    status?.fullBackupOverdue && "Full Backup đã quá hai chu kỳ.",
    status?.fullBackupAgeSeconds == null && "Chưa xác định tuổi Full Backup.",
    status?.tempFreeBytes == null && "Chưa đọc được dung lượng tạm.",
    status?.tempFreeBytes != null &&
      status.lastFullBackup &&
      status.tempFreeBytes < status.lastFullBackup.sizeBytes &&
      "Không đủ dung lượng tạm cho một bản sao nén.",
    (drill.status === "FAIL" || drill.status === "PARTIAL") &&
      "Lần diễn tập gần nhất chưa xác minh đủ dữ liệu.",
  ].filter(Boolean);
  const attention =
    archiveWarning ||
    issues.length > 0 ||
    model.incomplete ||
    model.error ||
    model.unconfirmed ||
    status?.operationStatus === "FAILED" ||
    status?.operationError ||
    !status?.scanConfirmed ||
    !status.stateAvailable;
  const serviceState = model.loading
    ? "Đang cập nhật"
    : !status
      ? "Mất kết nối"
      : attention
        ? "Cần kiểm tra"
        : model.tracked || status.operationStatus === "RUNNING"
          ? "Đang xử lý"
          : "Sẵn sàng";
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
              : `Full Restore · ${drill.status} · ${drill.finishedAt ? formatDateTime(drill.finishedAt) : ""}`}
          </p>
          {drill.status !== "NONE" && (
            <p>
              PITR ·{" "}
              {drill.PITR_REPLAY === "PASS" || drill.PITR_REPLAY === "FAIL"
                ? drill.PITR_REPLAY
                : "Chưa kiểm thử"}
            </p>
          )}
        </article>
        <article className={styles.summaryCard}>
          <h2>Trạng thái dịch vụ</h2>
          <p>{serviceState}</p>
        </article>
      </div>
      <section className={styles.warningCard}>
        <h2>Chỉ số vận hành</h2>
        <dl className={styles.operationFacts}>
          <div>
            <dt>Tuổi Full Backup</dt>
            <dd>
              {status?.fullBackupAgeSeconds != null
                ? `${Math.floor(status.fullBackupAgeSeconds / 3600)} giờ ${Math.floor(status.fullBackupAgeSeconds / 60) % 60} phút`
                : "Chưa xác định"}
            </dd>
          </div>
          <div>
            <dt>Giao dịch chờ lâu nhất</dt>
            <dd>
              {status?.binlogHealth === "IDLE"
                ? "Không có giao dịch chờ"
                : status?.unarchivedAgeSeconds != null
                  ? `${status.unarchivedAgeSeconds} giây`
                  : "Chưa xác định"}
            </dd>
          </div>
          <div>
            <dt>Dung lượng tạm còn trống</dt>
            <dd>
              {status?.tempFreeBytes != null
                ? `${(status.tempFreeBytes / 1024 / 1024).toLocaleString("vi-VN", { maximumFractionDigits: 1 })} MiB`
                : "Chưa xác định"}
            </dd>
          </div>
          <div>
            <dt>Diễn tập đạt gần nhất</dt>
            <dd>
              {status?.lastSuccessfulDrillAt
                ? formatDateTime(status.lastSuccessfulDrillAt)
                : "Chưa ghi nhận"}
            </dd>
          </div>
          <div>
            <dt>Lỗi gần nhất</dt>
            <dd>
              {status?.lastBackupErrorAt
                ? formatDateTime(status.lastBackupErrorAt)
                : "Chưa ghi nhận"}
            </dd>
          </div>
        </dl>
      </section>
      <section className={styles.warningCard}>
        <h2>Cảnh báo cần chú ý</h2>
        {status && issues.map((issue) => <p key={String(issue)}>{issue}</p>)}
        {status?.missingBinlogs?.length ? (
          <p role="alert">Thiếu binlog {status.missingBinlogs.join(", ")}</p>
        ) : null}
        {status?.lastBinlogArchiveError && (
          <p role="alert">Lỗi lưu binlog. Xem thẻ Khôi phục PITR.</p>
        )}
        {status?.binlogHealth === "STALE" && (
          <p role="alert">Đã quá hai chu kỳ quét binlog.</p>
        )}
        {(!status?.binlogHealth || status.binlogHealth === "UNKNOWN") && (
          <p>Chưa xác định được độ trễ lưu binlog.</p>
        )}
        {recentWarnings.length
          ? recentWarnings.map((entry) => (
              <p key={entry.seq}>{entry.message}</p>
            ))
          : !attention && <p>Không có cảnh báo mới.</p>}
      </section>
    </div>
  );
}
