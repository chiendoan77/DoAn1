import { describe, expect, it } from "vitest";
import { formatDate, formatDateTime, formatMoney } from "./format";

describe("định dạng chung", () => {
  it("định dạng tiền Việt Nam", () => {
    expect(formatMoney(1_200_000)).toContain("1.200.000");
  });

  it("định dạng ngày và giờ 24 giờ", () => {
    expect(formatDate("2026-12-09T12:00:00Z")).toMatch(/09\/12\/2026/);
    expect(formatDateTime("2026-12-09T12:00:00Z")).toMatch(
      /\d{2}\/\d{2}\/2026/,
    );
  });
});
