import { afterEach, describe, expect, it, vi } from "vitest";
import { rotateRefreshToken } from "./refresh-coordinator";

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

  it("forwards the client address headers to the gateway", async () => {
    const fetchMock = vi.fn<typeof fetch>(
      async () => ({ ok: true, json: async () => ({}) }) as Response,
    );
    vi.stubGlobal("fetch", fetchMock);

    await rotateRefreshToken("another-refresh-token", "http://gateway.test", {
      "x-forwarded-for": "198.51.100.7",
    });

    const init = fetchMock.mock.calls[0][1];
    expect(init?.headers).toMatchObject({ "x-forwarded-for": "198.51.100.7" });
  });
});
