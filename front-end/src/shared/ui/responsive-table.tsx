import { ReactNode } from "react";

type Props = {
  label: string;
  headers: Array<{ label: string; scope?: "col" | "row" }>;
  children: ReactNode;
};

export function ResponsiveTable({ label, headers, children }: Props) {
  return (
    <div className="overflow-x-auto">
      <table
        className="w-full min-w-[720px] border-collapse text-left text-sm"
        aria-label={label}
      >
        <thead className="bg-surface-muted text-muted">
          <tr>
            {headers.map((header) => (
              <th
                key={header.label}
                scope={header.scope ?? "col"}
                className="border-b border-border px-4 py-3"
              >
                {header.label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>{children}</tbody>
      </table>
    </div>
  );
}
