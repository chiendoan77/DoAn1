"use client";

import { Button } from "@/shared/ui/button";
import { SiteHeader } from "@/shared/layout/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { PageHeader } from "@/shared/ui/page-header";
import { Tabs } from "@/shared/ui/tabs";
import styles from "./backups-page.module.css";
import {
  useAdminBackupsViewModel,
  type TabId,
} from "@/features/admin/view-model/use-backups";

import { BackupOverview } from "./backup-overview";
import { BackupList } from "./backup-list";
import { BackupDrill } from "./backup-drill";
import { BackupRestore } from "./backup-restore";
import { BackupCompare } from "./backup-compare";
import { BackupLog } from "./backup-log";
import { formatRestoreTime } from "./backup-time";

export function AdminBackupsPage() {
  const model = useAdminBackupsViewModel();
  const {
    tab,
    setTab,
    busy,
    loading,
    error,
    createBackup,
    confirmDrill,
    setConfirmDrill,
    startDrill,
    confirmRestore,
    setConfirmRestore,
    startRestore,
    selectedRestoreBackup,
    restoreTargetTime,
  } = model;

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section
        id="content-start"
        tabIndex={-1}
        className={styles.adminBackupsLayout}
      >
        <div className={styles.adminBackupsContent}>
          <PageHeader
            title="Sao lưu và khôi phục dữ liệu"
            description="Quản trị Full Backup, diễn tập restore và so sánh dữ liệu."
            action={
              tab === "backups" ? (
                <Button
                  type="button"
                  disabled={busy || loading}
                  onClick={() => void createBackup()}
                >
                  Chạy backup ngay
                </Button>
              ) : null
            }
          />

          {error && (
            <p role="alert" className={styles.errorMessage}>
              {error}
            </p>
          )}
          {!loading && (!model.status || model.incomplete) && (
            <p role="alert" className={styles.errorMessage}>
              {!model.status
                ? "Mất kết nối với trạng thái sao lưu. Đang thử lại."
                : "Chưa tải đủ danh sách hoặc kết quả. Đang thử lại."}
            </p>
          )}
          {model.unconfirmed ? (
            <p role="alert" className={styles.errorMessage}>
              {model.unconfirmed}
            </p>
          ) : (
            model.operationMessage && (
              <p role="status" className={styles.operationNotice}>
                {model.operationMessage}
                {model.status?.operationDurationMs != null &&
                  (!model.tracked ||
                    model.status.operationId === model.tracked.id) && (
                    <>
                      {" "}
                      · {Math.floor(
                        model.status.operationDurationMs / 1000,
                      )}{" "}
                      giây
                    </>
                  )}
              </p>
            )
          )}
          {!model.tracked && model.status?.operationStatus === "FAILED" && (
            <p role="alert" className={styles.errorMessage}>
              {model.status.operationError ||
                "Tác vụ không hoàn tất. Kiểm tra nhật ký trước khi thử lại."}
            </p>
          )}

          <div className={styles.tabList}>
            <Tabs
              label="Chức năng sao lưu"
              value={tab}
              onChange={(value) => setTab(value as TabId)}
              tabs={[
                { id: "overview", label: "Tổng quan" },
                { id: "backups", label: "Bản sao lưu" },
                { id: "drill", label: "Diễn tập" },
                { id: "restore", label: "Khôi phục PITR" },
                { id: "compare", label: "So sánh dữ liệu" },
              ]}
            />
          </div>

          {tab === "overview" && <BackupOverview model={model} />}

          {tab === "backups" && <BackupList model={model} />}

          {tab === "drill" && <BackupDrill model={model} />}

          {tab === "restore" && <BackupRestore model={model} />}

          {tab === "compare" && <BackupCompare model={model} />}
        </div>

        <BackupLog model={model} />
      </section>
      <ConfirmDialog
        open={model.confirmPrepare}
        title="Chuyển binlog trên MySQL chính?"
        description="Worker sẽ kiểm tra và lưu các file đã đóng lên R2, chuyển sang file mới rồi xác minh lại. MySQL có thể dọn log hết hạn khi chuyển file. Chỉ tiếp tục khi MySQL chính đang hoạt động."
        requireText="BINLOG"
        confirmLabel="Chuyển và lưu binlog"
        loading={busy}
        onCancel={() => model.setConfirmPrepare(false)}
        onConfirm={() => void model.startPrepare()}
      />
      <ConfirmDialog
        open={confirmDrill}
        title="Bắt đầu diễn tập restore?"
        description={`Dữ liệu hiện tại của sáu schema trên mysql-recovery sẽ bị xóa và thay bằng ${model.drillBackupId || "Full Backup mới nhất"}. Hãy hủy nếu đang điều tra. Diễn tập này chưa kiểm thử PITR.`}
        requireText="DIEN TAP"
        confirmLabel="Bắt đầu diễn tập"
        loading={busy}
        onCancel={() => setConfirmDrill(false)}
        onConfirm={() => void startDrill()}
      />
      <ConfirmDialog
        open={confirmRestore}
        title="Xác nhận khôi phục PITR?"
        description="Thao tác sẽ xóa và dựng lại dữ liệu trên mysql-recovery theo thời điểm đã chọn. MySQL chính không bị ghi đè."
        confirmLabel="Khôi phục vào recovery"
        requireText="KHOI PHUC"
        loading={busy}
        onCancel={() => setConfirmRestore(false)}
        onConfirm={() => void startRestore()}
      >
        <p>
          Backup: {selectedRestoreBackup?.backupId ?? "—"}
          <br />
          Thời điểm:{" "}
          {restoreTargetTime
            ? formatRestoreTime(new Date(restoreTargetTime))
            : "—"}
        </p>
      </ConfirmDialog>
    </main>
  );
}
