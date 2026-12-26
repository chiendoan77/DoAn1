import type { AdminBackupsViewModel } from "../view-model/use-backups";
import { Button } from "@/shared/ui/button";
import { Select } from "@/shared/ui/select";
import styles from "./backups-page.module.css";

type Props = {
  model: Pick<
    AdminBackupsViewModel,
    | "schema"
    | "setSchema"
    | "tables"
    | "setTables"
    | "busy"
    | "runCompare"
    | "compareResult"
    | "selectedTable"
    | "setSelectedTable"
    | "selected"
  >;
};

export function BackupCompare({ model }: Props) {
  const {
    schema,
    setSchema,
    tables,
    setTables,
    busy,
    runCompare,
    compareResult,
    selectedTable,
    setSelectedTable,
    selected,
  } = model;
  return (
    <div className={styles.tabPanel} role="tabpanel">
      <div className={styles.compareToolbar}>
        <label>
          Schema
          <Select
            value={schema}
            onChange={(event) => setSchema(event.target.value)}
          >
            <option value="doan1_identity">doan1_identity</option>
            <option value="doan1_profile">doan1_profile</option>
            <option value="doan1_catalog">doan1_catalog</option>
            <option value="doan1_booking">doan1_booking</option>
            <option value="doan1_notification">doan1_notification</option>
            <option value="doan1_review">doan1_review</option>
          </Select>
        </label>
        <label>
          Tùy chọn bảng
          <input
            value={tables}
            onChange={(event) => setTables(event.target.value)}
            placeholder="users, providers"
          />
        </label>
        <Button type="button" disabled={busy} onClick={() => void runCompare()}>
          So sánh
        </Button>
      </div>
      {compareResult && (
        <>
          <table
            className={styles.dataTable}
            aria-label="Tóm tắt so sánh dữ liệu"
          >
            <thead>
              <tr>
                <th scope="col">Bảng</th>
                <th scope="col">Primary</th>
                <th scope="col">Recovery</th>
                <th scope="col">Trạng thái</th>
              </tr>
            </thead>
            <tbody>
              {compareResult.tables.map((table) => (
                <tr
                  key={table.name}
                  className={
                    selectedTable === table.name
                      ? styles.selectedRow
                      : undefined
                  }
                  onClick={() => setSelectedTable(table.name)}
                >
                  <td>{table.name}</td>
                  <td>{table.primaryRows}</td>
                  <td>{table.recoveryRows}</td>
                  <td>{table.status}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {selected && (
            <section className={styles.detailCard}>
              <p>Chỉ đọc. Nội dung hiển thị cho Admin, cột nhạy cảm đã che.</p>
              <h3>Dòng nghi bị xóa</h3>
              {selected.missingInPrimary.map((row) => (
                <p key={row.key}>
                  {row.key}: {JSON.stringify(row.row)}
                </p>
              ))}
              <h3>Dòng mới ở primary</h3>
              {selected.addedInPrimary.map((row) => (
                <p key={row.key}>{row.key}</p>
              ))}
              <h3>Dòng bị sửa (tên cột)</h3>
              {selected.changed.map((row) => (
                <p key={row.key}>
                  {row.key}: {row.columns.join(", ")}
                </p>
              ))}
              {selected.truncated && <p>Kết quả đã cắt ở giới hạn 50 dòng.</p>}
            </section>
          )}
        </>
      )}
    </div>
  );
}
