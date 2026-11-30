import { afterEach, describe, expect, it, vi } from "vitest";
import { rotateRefreshToken } from "../lib/refresh-coordinator";

describe("BFF refresh coordination", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("rotates a refresh token once for concurrent expired-session requests", async () => {
    const fetchMock = vi.fn(async () => {
      await new Promise((resolve) => setTimeout(resolve, 10));
      return {
        ok: true,
        json: async () => ({ accessToken: "new-access", refreshToken: "new-refresh" }),
      } as Response;
    });
    vi.stubGlobal("fetch", fetchMock);

    const results = await Promise.all([
      rotateRefreshToken("old-refresh-token", "http://gateway.test"),
      rotateRefreshToken("old-refresh-token", "http://gateway.test"),
    ]);

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(results).toEqual([
      { ok: true, tokens: { accessToken: "new-access", refreshToken: "new-refresh" } },
      { ok: true, tokens: { accessToken: "new-access", refreshToken: "new-refresh" } },
    ]);
  });
});
