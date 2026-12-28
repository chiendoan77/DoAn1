import { describe, expect, it } from "vitest";
import { clientForwardedHeaders } from "./client-ip";

describe("clientForwardedHeaders", () => {
  it("forwards only the last X-Forwarded-For value added by the trusted proxy", () => {
    const headers = new Headers({
      "x-forwarded-for": "10.9.9.9, 198.51.100.7",
    });
    expect(clientForwardedHeaders(headers)).toEqual({
      "x-forwarded-for": "198.51.100.7",
    });
  });

  it("falls back to X-Real-IP and then to nothing", () => {
    expect(
      clientForwardedHeaders(new Headers({ "x-real-ip": "203.0.113.5" })),
    ).toEqual({
      "x-forwarded-for": "203.0.113.5",
    });
    expect(clientForwardedHeaders(new Headers())).toEqual({});
  });

  it("caps the forwarded value length", () => {
    const result = clientForwardedHeaders(
      new Headers({ "x-forwarded-for": "a".repeat(200) }),
    );
    expect(result["x-forwarded-for"]).toHaveLength(64);
  });
});
