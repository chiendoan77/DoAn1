import type { AdminBackupsViewModel } from "@/features/admin/view-model/use-backups";
import { Button } from "@/shared/ui/button";
import { Select } from "@/shared/ui/select";
import styles from "./backups-page.module.css";

type Props = {
  model: Pick<
    AdminBackupsViewModel,
    | "drill"
    | "busy"
    | "backups"
    | "drillBackupId"
    | "setDrillBackupId"
    | "setConfirmDrill"
  >;
};

export function BackupDrill({ model }: Props) {
  const {
    drill,
    busy,
    backups,
    drillBackupId,
    setDrillBackupId,
    setConfirmDrill,
  } = model;
  const running = drill.status === "RUNNING";
  return (
    <div className={styles.tabPanel} role="tabpanel">
      <section className={styles.detailCard} aria-live="polite">
        <h2>Trạng thái lần gần nhất</h2>
        {drill.status === "NONE" ? (
          <p>Chưa có diễn tập.</p>
        ) : (
          <>
            <p>Full Restore · {drill.FULL_RESTORE ?? drill.status}</p>
            <p>
              PITR ·{" "}
              {drill.PITR_REPLAY === "PASS" || drill.PITR_REPLAY === "FAIL"
                ? drill.PITR_REPLAY
                : "Chưa kiểm thử"}
            </p>
            {drill.jobId && <p>Mã tác vụ · {drill.jobId}</p>}
            {drill.drillId && <p>Mã kết quả · {drill.drillId}</p>}
            {drill.backupFile && (
              <p>
                {drill.backupFile} · {drill.durationMs} ms
              </p>
            )}
            {drill.verificationLevel === "SNAPSHOT_CONTENT" && (
              <p>
                Đã xác minh nội dung {drill.verifiedTables} bảng theo snapshot.
              </p>
            )}
            {drill.status === "PARTIAL" && (
              <p role="alert">
                Chưa đủ bằng chứng để xác nhận dữ liệu khớp bản gốc.
              </p>
            )}
            {drill.status === "FAIL" && (
              <p className={styles.errorMessage} role="alert">
                {drill.imported && "Đã nạp nhưng chưa xác minh thành công. "}
                {drill.failureReason} {drill.failedStep} {drill.mismatch}
              </p>
            )}
          </>
        )}
        {drill.steps?.map((step) => (
          <p key={step.name} className={styles.stepRow}>
            <strong>{step.status}</strong> {step.name} · {step.detail}
          </p>
        ))}
      </section>
      <label>
        Bản sao diễn tập
        <Select
          disabled={busy || running}
          value={drillBackupId}
          onChange={(event) => setDrillBackupId(event.target.value)}
        >
          <option value="">Full Backup mới nhất</option>
          {backups.map((backup) => (
            <option key={backup.backupId} value={backup.backupId}>
              {backup.backupId}
            </option>
          ))}
        </Select>
      </label>
      <Button
        type="button"
        disabled={busy || running}
        onClick={() => setConfirmDrill(true)}
      >
        Bắt đầu diễn tập
      </Button>
      {running && <p>Diễn tập đang chạy. Nút sẽ bật lại sau khi hoàn tất.</p>}
    </div>
  );
}
