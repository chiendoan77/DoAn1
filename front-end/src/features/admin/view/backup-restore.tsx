import type { AdminBackupsViewModel } from "../view-model/use-backups";
import { Button } from "@/shared/ui/button";
import { Select } from "@/shared/ui/select";
import { formatDateTime } from "@/shared/lib/format";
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
    | "latestBinlog"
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
    latestBinlog,
    restoreBackupHasBinlog,
    busy,
    restoreTimeValid,
    setConfirmRestore,
  } = model;
  return (
    <div className={styles.tabPanel} role="tabpanel">
      <section className={styles.detailCard}>
        <h2>Khôi phục tới một thời điểm (PITR)</h2>
        <p>
          Chọn Full Backup và thời điểm đích. Thao tác sẽ làm mới dữ liệu trong
          mysql-recovery; MySQL chính không bị ghi đè.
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
              max={dateTimeLocalValue(latestBinlog?.lastModified)}
              value={restoreTargetTime}
              onChange={(event) => setRestoreTargetTime(event.target.value)}
            />
          </label>
        </div>
        {selectedRestoreBackup && latestBinlog && (
          <p>
            Khoảng thời gian khả dụng:{" "}
            {formatRestoreTime(selectedRestoreBackup.createdAt)}
            {" – "}
            {formatRestoreTime(latestBinlog.lastModified)}.
          </p>
        )}
        {!backups.length && <p>Chưa có Full Backup để khôi phục.</p>}
        {selectedRestoreBackup && !restoreBackupHasBinlog && (
          <p role="alert" className={styles.errorMessage}>
            Chưa có Binlog bắt đầu của bản backup này. Hãy archive Binlog trước
            khi PITR.
          </p>
        )}
        {status?.operation === "restore_recovery" &&
          status.operationStatus === "RUNNING" && (
            <p role="status">
              Đang khôi phục vào recovery instance:{" "}
              {status.operationPhase ?? "đang xử lý"}.
            </p>
          )}
        {status?.lastRestore && (
          <p>
            PITR gần nhất: {formatRestoreTime(status.lastRestore.targetTime)} ·{" "}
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
