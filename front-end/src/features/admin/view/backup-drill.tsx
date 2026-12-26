import type { AdminBackupsViewModel } from "../view-model/use-backups";
import { Button } from "@/shared/ui/button";
import styles from "./backups-page.module.css";

type Props = {
  model: Pick<AdminBackupsViewModel, "drill" | "busy" | "setConfirmDrill">;
};

export function BackupDrill({ model }: Props) {
  const { drill, busy, setConfirmDrill } = model;
  return (
    <div className={styles.tabPanel} role="tabpanel">
      <section className={styles.detailCard}>
        <h2>Trạng thái lần gần nhất</h2>
        <p>
          {drill.status === "NONE"
            ? "Chưa có diễn tập."
            : `${drill.status} · ${drill.durationMs ?? 0} ms`}
        </p>
        {drill.steps?.map((step) => (
          <p key={step.name} className={styles.stepRow}>
            <strong>{step.status}</strong> {step.name}: {step.detail}
          </p>
        ))}
        {drill.status === "FAIL" && (
          <p className={styles.errorMessage}>{drill.failureReason}</p>
        )}
      </section>
      <Button
        type="button"
        disabled={busy || drill.status === "RUNNING"}
        onClick={() => setConfirmDrill(true)}
      >
        Bắt đầu diễn tập
      </Button>
      {drill.status === "RUNNING" && (
        <p>Diễn tập đang chạy. Nút sẽ bật lại sau khi hoàn tất.</p>
      )}
    </div>
  );
}
