import { afterEach, describe, expect, it, vi } from "vitest";
import { rotateRefreshToken } from "./refresh-coordinator";

describe("BFF refresh coordination", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("rotates a refresh token once for concurrent expired-session requests", async () => {
    const fetchMock = vi.fn(async () => {
      await new Promise((resolve) => setTimeout(resolve, 10));
      return {
        ok: true,
        json: async () => ({
          accessToken: "new-access",
          refreshToken: "new-refresh",
        }),
      } as Response;
    });
    vi.stubGlobal("fetch", fetchMock);

    const results = await Promise.all([
      rotateRefreshToken("old-refresh-token", "http://gateway.test"),
      rotateRefreshToken("old-refresh-token", "http://gateway.test"),
    ]);

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(results).toEqual([
      {
        ok: true,
        tokens: { accessToken: "new-access", refreshToken: "new-refresh" },
      },
      {
        ok: true,
        tokens: { accessToken: "new-access", refreshToken: "new-refresh" },
      },
    ]);
  });

  it("reuses a recent rotation for a late request still carrying the old refresh token", async () => {
    const fetchMock = vi.fn(
      async () =>
        ({
          ok: true,
          json: async () => ({
            accessToken: "late-access",
            refreshToken: "late-refresh",
          }),
        }) as Response,
    );
    vi.stubGlobal("fetch", fetchMock);

    await rotateRefreshToken("late-old-token", "http://gateway.test");
    const late = await rotateRefreshToken(
      "late-old-token",
      "http://gateway.test",
    );

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(late).toEqual({
      ok: true,
      tokens: { accessToken: "late-access", refreshToken: "late-refresh" },
    });
  });

  it("does not cache failed rotations", async () => {
    const fetchMock = vi.fn(
      async () => new Response("denied", { status: 401 }),
    );
    vi.stubGlobal("fetch", fetchMock);

    await rotateRefreshToken("failed-old-token", "http://gateway.test");
    await rotateRefreshToken("failed-old-token", "http://gateway.test");

    expect(fetchMock).toHaveBeenCalledTimes(2);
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
