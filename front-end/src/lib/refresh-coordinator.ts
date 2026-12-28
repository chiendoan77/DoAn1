import { createHash } from "node:crypto";

export type RefreshedTokens = {
  accessToken?: string;
  expiresIn?: number;
  refreshToken?: string;
  refreshExpiresIn?: number;
  account?: unknown;
};

export type RefreshOutcome =
  | { ok: true; tokens: RefreshedTokens }
  | {
      ok: false;
      status: number;
      body: ArrayBuffer;
      contentType: string | null;
    };

const inFlight = new Map<string, Promise<RefreshOutcome>>();

// Parallel requests can still carry the refresh cookie from before the rotation was stored.
// Replaying that old token would look like reuse to identity and revoke the whole session,
// so recent successful rotations are returned for the same old token for a short window.
const REUSE_WINDOW_MS = 30_000;
const recentlyRotated = new Map<
  string,
  { outcome: RefreshOutcome; expiresAt: number }
>();

function rememberRotation(key: string, outcome: RefreshOutcome) {
  if (!outcome.ok) return;
  const now = Date.now();
  for (const [existingKey, entry] of recentlyRotated) {
    if (entry.expiresAt <= now) recentlyRotated.delete(existingKey);
  }
  recentlyRotated.set(key, { outcome, expiresAt: now + REUSE_WINDOW_MS });
}

export function rotateRefreshToken(
  refreshToken: string,
  gatewayUrl: string,
  extraHeaders: Record<string, string> = {},
): Promise<RefreshOutcome> {
  const key = createHash("sha256").update(refreshToken).digest("hex");
  const current = inFlight.get(key);
  if (current) return current;
  const recent = recentlyRotated.get(key);
  if (recent && recent.expiresAt > Date.now())
    return Promise.resolve(recent.outcome);

  const pending = fetch(new URL("/api/auth/refresh", gatewayUrl), {
    method: "POST",
    headers: { "content-type": "application/json", ...extraHeaders },
    body: JSON.stringify({ refreshToken }),
    cache: "no-store",
  })
    .then(async (response): Promise<RefreshOutcome> => {
      if (response.ok) {
        const outcome: RefreshOutcome = {
          ok: true,
          tokens: (await response.json()) as RefreshedTokens,
        };
        rememberRotation(key, outcome);
        return outcome;
      }
      return {
        ok: false,
        status: response.status,
        body: await response.arrayBuffer(),
        contentType: response.headers.get("content-type"),
      };
    })
    .finally(() => {
      if (inFlight.get(key) === pending) inFlight.delete(key);
    });

  inFlight.set(key, pending);
  return pending;
}
