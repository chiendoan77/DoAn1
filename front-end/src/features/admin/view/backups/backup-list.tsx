import type { AdminBackupsViewModel } from "@/features/admin/view-model/use-backups";
import { AdminSearch } from "@/shared/components/admin-search";
import { formatDateTime } from "@/shared/utils/format";
import styles from "./backups-page.module.css";

type Props = {
  model: Pick<
    AdminBackupsViewModel,
    "search" | "setSearch" | "loading" | "filteredBackups" | "binlogs"
  >;
};

export function BackupList({ model }: Props) {
  const { search, setSearch, loading, filteredBackups, binlogs } = model;
  return (
    <div className={styles.tabPanel} role="tabpanel">
      <AdminSearch
        id="admin-backup-search"
        label="Tìm bản Full Backup"
        value={search}
        onChange={setSearch}
      />
      <div className={styles.tableCard}>
        <h2>Full Backup</h2>
        {loading ? (
          <p role="status">Đang tải...</p>
        ) : filteredBackups.length ? (
          <table className={styles.dataTable}>
            <thead>
              <tr>
                <th scope="col">Backup</th>
                <th scope="col">Thời gian</th>
                <th scope="col">Dung lượng</th>
                <th scope="col">SHA256</th>
              </tr>
            </thead>
            <tbody>
              {filteredBackups.map((item) => (
                <tr key={item.backupId}>
                  <td>{item.backupId}</td>
                  <td>{formatDateTime(item.createdAt)}</td>
                  <td>{Math.round(item.sizeBytes / 1024 / 1024)} MB</td>
                  <td className={styles.hashCell}>{item.sha256}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : (
          <p>Chưa có bản Full Backup.</p>
        )}
      </div>
      <div className={styles.tableCard}>
        <h2>Binlog</h2>
        {binlogs.length ? (
          <table className={styles.dataTable}>
            <thead>
              <tr>
                <th scope="col">Tên file</th>
                <th scope="col">Dung lượng</th>
                <th scope="col">Thời gian</th>
              </tr>
            </thead>
            <tbody>
              {binlogs.map((item) => (
                <tr key={item.file}>
                  <td>{item.file}</td>
                  <td>{item.sizeBytes} bytes</td>
                  <td>{formatDateTime(item.lastModified)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : (
          <p>Chưa có Binlog đã archive.</p>
        )}
      </div>
    </div>
  );
}
