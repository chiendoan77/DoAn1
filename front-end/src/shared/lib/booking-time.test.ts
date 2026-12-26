import { describe, expect, it } from "vitest";
import { vietnamInputToIso, vietnamInputValue } from "./booking-time";

describe("booking time in Vietnam timezone", () => {
  it("reads a datetime-local value as Vietnam time regardless of device zone", () => {
    expect(vietnamInputToIso("2026-12-21T10:00")).toBe(
      "2026-12-21T03:00:00.000Z",
    );
  });

  it("formats an instant as Vietnam wall-clock time for the input", () => {
    expect(vietnamInputValue(new Date("2026-12-21T03:00:00Z"))).toBe(
      "2026-12-21T10:00",
    );
  });

  it("round-trips through the input format", () => {
    const iso = vietnamInputToIso("2026-12-31T23:30");
    expect(vietnamInputValue(new Date(iso))).toBe("2026-12-31T23:30");
  });
});
