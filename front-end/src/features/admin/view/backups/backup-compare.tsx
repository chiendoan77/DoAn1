import type { AdminBackupsViewModel } from "@/features/admin/view-model/use-backups";
import type { CompareTable, CompareResult } from "@/features/admin/model/backup-types";
import { Button } from "@/shared/ui/button";
import { Select } from "@/shared/ui/select";
import styles from "./backups-page.module.css";

const side = {
  PRIMARY: "primary",
  RECOVERY: "recovery",
  BOTH: "cả hai nguồn",
};

function tableStatus(table: CompareTable) {
  switch (table.status) {
    case "MISSING_TABLE":
      return table.missingIn
        ? `Thiếu bảng ở ${side[table.missingIn]}`
        : "Thiếu bảng";
    case "STRUCTURE_DIFFERENT":
      return "Khác cấu trúc";
    case "DIFFERENT":
      return "Khác dữ liệu";
    case "SAME":
      return "Trùng khi đọc";
    default:
      return table.skippedReason ?? "Chưa xác minh";
  }
}

function Summary({ result }: { result: CompareResult }) {
  const complete =
    result.complete &&
    !result.reason &&
    !result.missingIn &&
    (result.consistency === "FROZEN" ||
      result.consistency === "OBSERVED_STABLE") &&
    result.unprocessedTables?.length === 0 &&
    result.tables.length > 0 &&
    result.tables.length === result.requestedTableCount &&
    result.comparedTableCount === result.requestedTableCount &&
    result.tables.every((t) => t.status === "SAME" || t.status === "DIFFERENT");

  return (
    <section
      className={styles.warningCard}
      role={complete ? "status" : "alert"}
    >
      <h2>
        {complete ? "Đã đối chiếu đủ số bảng yêu cầu" : "Kết quả chưa đầy đủ"}
      </h2>
      <p>
        {result.schema} · Đã so sánh {result.comparedTableCount ?? "?"}/
        {result.requestedTableCount ?? "?"} bảng
      </p>
      {result.missingIn && <p>Thiếu schema ở {side[result.missingIn]}.</p>}
      {result.reason === "TIMEOUT" && <p>Đã hết thời gian 60 giây.</p>}
      {result.reason === "NO_TABLES" && <p>Không có bảng để so sánh.</p>}
      {!!result.unprocessedTables?.length && (
        <p>
          Chưa đối chiếu được dữ liệu của {result.unprocessedTables.join(", ")}.
        </p>
      )}
      {result.consistency !== "FROZEN" && (
        <p>
          {result.consistency === "SOURCE_CHANGED"
            ? "Nguồn dữ liệu thay đổi trong lúc đọc."
            : "Chưa xác nhận cả hai nguồn đã khóa ghi."}{" "}
          Kết quả chỉ để tham khảo.
        </p>
      )}
    </section>
  );
}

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
            disabled={busy}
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
            disabled={busy}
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
          <Summary result={compareResult} />
          <div className={styles.tableCard}>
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
                    <td>
                      <button
                        type="button"
                        aria-pressed={selectedTable === table.name}
                        onClick={() => setSelectedTable(table.name)}
                      >
                        {table.name}
                      </button>
                    </td>
                    <td>{table.primaryRows ?? "—"}</td>
                    <td>{table.recoveryRows ?? "—"}</td>
                    <td>{tableStatus(table)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {selected?.status === "DIFFERENT" && compareResult.consistency && (
            <section className={styles.detailCard}>
              <h2>{selected.name}</h2>
              <p>
                Dữ liệu xem trước đã che thông tin nhạy cảm. Không dùng để nạp
                lại SQL.
              </p>
              <h3>Thiếu ở primary ({selected.missingCount})</h3>
              {selected.missingInPrimary.map((row, index) => (
                <p key={index}>
                  {row.key} · {JSON.stringify(row.row)}
                </p>
              ))}
              <h3>Chỉ có ở primary ({selected.addedCount})</h3>
              {selected.addedInPrimary.map((row, index) => (
                <p key={index}>{row.key}</p>
              ))}
              <h3>Dòng có giá trị khác ({selected.changedCount})</h3>
              {selected.changed.map((row, index) => (
                <p key={index}>
                  {row.key} · {row.columns.join(", ")}
                </p>
              ))}
              {selected.truncated && (
                <p>
                  Chỉ hiển thị tối đa 50 dòng mỗi nhóm. Số đếm bao gồm tất cả
                  dòng đã đối chiếu.
                </p>
              )}
            </section>
          )}
        </>
      )}
    </div>
  );
}
