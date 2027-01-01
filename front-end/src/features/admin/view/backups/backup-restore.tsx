import type { AdminBackupsViewModel } from "@/features/admin/view-model/use-backups";
import { Button } from "@/shared/ui/button";
import { Select } from "@/shared/ui/select";
import { formatDateTime } from "@/shared/utils/format";
import styles from "./backups-page.module.css";
import { dateTimeLocalValue, formatRestoreTime } from "./backup-time";

type Props = {
  model: Pick<
    AdminBackupsViewModel,
    | "backups"
    | "status"
    | "restoreBackupId"
    | "setRestoreBackupId"
    | "restoreTargetTime"
    | "setRestoreTargetTime"
    | "selectedRestoreBackup"
    | "restoreLimit"
    | "preparing"
    | "setConfirmPrepare"
    | "restoreBackupHasBinlog"
    | "busy"
    | "restoreTimeValid"
    | "setConfirmRestore"
  >;
};

export function BackupRestore({ model }: Props) {
  const {
    backups,
    status,
    restoreBackupId,
    setRestoreBackupId,
    restoreTargetTime,
    setRestoreTargetTime,
    selectedRestoreBackup,
    restoreLimit,
    preparing,
    setConfirmPrepare,
    restoreBackupHasBinlog,
    busy,
    restoreTimeValid,
    setConfirmRestore,
  } = model;
  const time = (value?: string | null) =>
    value ? formatRestoreTime(value) : "Chưa xác định";
  const running = status?.operationStatus === "RUNNING";
  return (
    <div className={styles.tabPanel} role="tabpanel">
      <section className={styles.detailCard}>
        <h2>Binlog trên MySQL chính</h2>
        {status?.missingBinlogs?.length ? (
          <p role="alert" className={styles.errorMessage}>
            Thiếu binlog {status.missingBinlogs.join(", ")}. Kiểm tra chuỗi
            trước khi chuyển file.
          </p>
        ) : null}
        {status?.lastBinlogArchiveError && (
          <p role="alert" className={styles.errorMessage}>
            {status.lastBinlogArchiveError.includes(
              "SOURCE_HISTORY_UNCERTAIN",
            ) || status.lastBinlogArchiveError.includes("BINLOG_NAME_CONFLICT")
              ? "Không xác nhận được nguồn hoặc trùng tên binlog. Giữ kho cũ chỉ đọc và kiểm tra kho ghi."
              : "Lưu binlog thất bại. Kiểm tra nhật ký worker và kết nối R2."}
          </p>
        )}
        <p>
          {status?.binlogHealth === "STALE"
            ? "Đã quá hai chu kỳ quét. Chưa xác định được độ trễ."
            : status?.binlogHealth === "IDLE"
              ? "Lần quét gần nhất không thấy giao dịch chờ lưu."
              : status?.binlogHealth === "PENDING" &&
                  status.unarchivedAgeSeconds != null
                ? `Giao dịch chờ lưu lâu nhất đã chờ ${status.unarchivedAgeSeconds} giây.`
                : "Chưa xác định được độ trễ lưu binlog."}
        </p>
        <p>
          {status?.binlogHealth === "PENDING" &&
            status.oldestUnarchivedCommitAt && (
              <>
                Giao dịch đầu tiên chưa lưu ·{" "}
                {time(status.oldestUnarchivedCommitAt)}
                <br />
              </>
            )}
          Lần thử quét gần nhất · {time(status?.lastBinlogScanAttemptAt)}
          <br />
          Quét thành công · {time(status?.lastBinlogScanAt)}
          <br />
          Chuyển file · {time(status?.lastBinlogRotationAt)}
          <br />
          Tải lên R2 thành công · {time(status?.lastBinlogUploadAt)}
          <br />
          Giao dịch đã xác minh gần nhất · {time(status?.lastVerifiedCommitAt)}
        </p>
        <Button
          type="button"
          disabled={
            busy || running || !status || Boolean(status.missingBinlogs?.length)
          }
          onClick={() => setConfirmPrepare(true)}
        >
          Chuẩn bị binlog
        </Button>
        {(preparing ||
          (running && status?.operation === "prepare_binlogs")) && (
          <p role="status">Đang chuẩn bị và xác minh binlog trên R2…</p>
        )}
      </section>
      <section className={styles.detailCard}>
        <h2>Khôi phục tới một thời điểm (PITR)</h2>
        <p>
          Chọn Full Backup và thời điểm đích. Worker sẽ kiểm tra chuỗi giao dịch
          trước khi thay dữ liệu trên mysql-recovery.
        </p>
        <p>
          <strong>Ảnh hồ sơ cần khôi phục riêng.</strong> Khách hàng và nhà cung
          cấp dùng chung kho ảnh R2. PITR chỉ khôi phục đường dẫn ảnh trong
          MySQL. Nếu ảnh bị mất hoặc ghi đè, hãy khôi phục tệp từ bản sao kho ảnh.
        </p>
        <div className={styles.compareToolbar}>
          <label htmlFor="pitr-backup">
            Full Backup
            <Select
              id="pitr-backup"
              required
              value={restoreBackupId}
              onChange={(event) => {
                setRestoreBackupId(event.target.value);
                setRestoreTargetTime("");
              }}
            >
              <option value="">Chọn Full Backup</option>
              {backups.map((backup) => (
                <option key={backup.backupId} value={backup.backupId}>
                  {backup.backupId} · {formatDateTime(backup.createdAt)}
                </option>
              ))}
            </Select>
          </label>
          <label htmlFor="pitr-target-time">
            Thời điểm cần khôi phục
            <input
              id="pitr-target-time"
              type="datetime-local"
              step={1}
              required
              min={dateTimeLocalValue(selectedRestoreBackup?.createdAt)}
              max={dateTimeLocalValue(restoreLimit)}
              disabled={
                !restoreLimit || !restoreBackupHasBinlog || busy || running
              }
              value={restoreTargetTime}
              onChange={(event) => setRestoreTargetTime(event.target.value)}
            />
          </label>
        </div>
        {selectedRestoreBackup && restoreLimit ? (
          <p>
            Khoảng có thể yêu cầu kiểm tra ·{" "}
            {formatRestoreTime(selectedRestoreBackup.createdAt)}
            {" – "}
            {formatRestoreTime(restoreLimit)}.
          </p>
        ) : (
          selectedRestoreBackup && (
            <p>
              Chưa đủ giao dịch đã xác minh sau bản sao để xác định thời điểm
              PITR.
            </p>
          )
        )}
        {!backups.length && <p>Chưa có Full Backup để khôi phục.</p>}
        {selectedRestoreBackup && !restoreBackupHasBinlog && (
          <p role="alert" className={styles.errorMessage}>
            Chưa có binlog bắt đầu của bản sao này. Hãy chuẩn bị binlog khi
            MySQL chính còn hoạt động.
          </p>
        )}
        {status?.operation === "restore_recovery" &&
          status.operationStatus === "RUNNING" && (
            <p role="status">
              Đang khôi phục vào recovery instance:{" "}
              {status.operationPhase ?? "đang xử lý"}.
            </p>
          )}
        {status?.lastRestoreError && (
          <p role="alert" className={styles.errorMessage}>
            Lần khôi phục PITR gần nhất thất bại. Kiểm tra chuỗi binlog, nhật ký
            và trạng thái mysql-recovery trước khi thử lại.
          </p>
        )}
        {status?.lastRestore && (
          <p>
            PITR thành công gần nhất ·{" "}
            {formatRestoreTime(status.lastRestore.targetTime)} ·{" "}
            {status.lastRestore.backupId}
          </p>
        )}
        <Button
          type="button"
          disabled={
            busy ||
            !selectedRestoreBackup ||
            !restoreBackupHasBinlog ||
            !restoreTimeValid
          }
          onClick={() => setConfirmRestore(true)}
        >
          Khôi phục tới thời điểm đã chọn
        </Button>
      </section>
    </div>
  );
}
