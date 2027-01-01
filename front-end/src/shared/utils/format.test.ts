import { describe, expect, it } from "vitest";
import { formatDateTime } from "./format";

describe("định dạng chung", () => {
  it("định dạng ngày và giờ 24 giờ", () => {
    const date = new Date(2026, 11, 9, 17, 5);
    const formatted = formatDateTime(date);
    expect(formatted).toContain("09/12/2026");
    expect(formatted).toContain("17:05");
    expect(formatDateTime(date.toISOString())).toBe(formatted);
  });
});
