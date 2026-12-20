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
  | { ok: false; status: number; body: ArrayBuffer; contentType: string | null };

const inFlight = new Map<string, Promise<RefreshOutcome>>();

export function rotateRefreshToken(
  refreshToken: string,
  gatewayUrl: string,
  extraHeaders: Record<string, string> = {},
): Promise<RefreshOutcome> {
  const key = createHash("sha256").update(refreshToken).digest("hex");
  const current = inFlight.get(key);
  if (current) return current;

  const pending = fetch(new URL("/api/auth/refresh", gatewayUrl), {
    method: "POST",
    headers: { "content-type": "application/json", ...extraHeaders },
    body: JSON.stringify({ refreshToken }),
    cache: "no-store",
  }).then(async (response): Promise<RefreshOutcome> => {
    if (response.ok) return { ok: true, tokens: await response.json() as RefreshedTokens };
    return {
      ok: false,
      status: response.status,
      body: await response.arrayBuffer(),
      contentType: response.headers.get("content-type"),
    };
  }).finally(() => {
    if (inFlight.get(key) === pending) inFlight.delete(key);
  });

  inFlight.set(key, pending);
  return pending;
}
