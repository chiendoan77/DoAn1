import { createPublicKey, verify } from "node:crypto";

export type SessionRole = "ADMIN" | "PROVIDER" | "CUSTOMER";
export type VerifiedAccessToken = { role: SessionRole; expired: boolean };

export function requiredRoleForPath(
  pathname: string,
): "ADMIN" | "PROVIDER" | "AUTHENTICATED" | null {
  if (pathname === "/admin" || pathname.startsWith("/admin/")) return "ADMIN";
  if (
    ["/provider-dashboard", "/provider"].some(
      (root) => pathname === root || pathname.startsWith(`${root}/`),
    )
  ) {
    return "PROVIDER";
  }
  if (
    ["/history", "/account"].some(
      (root) => pathname === root || pathname.startsWith(`${root}/`),
    )
  )
    return "AUTHENTICATED";
  return null;
}

export function verifyAccessToken(
  token: string,
  publicKeyBase64: string,
): VerifiedAccessToken | null {
  try {
    const [encodedHeader, encodedPayload, encodedSignature, extra] =
      token.split(".");
    if (
      !encodedHeader ||
      !encodedPayload ||
      !encodedSignature ||
      extra !== undefined
    )
      return null;
    const header = JSON.parse(
      Buffer.from(encodedHeader, "base64url").toString("utf8"),
    ) as { alg?: string };
    const payload = JSON.parse(
      Buffer.from(encodedPayload, "base64url").toString("utf8"),
    ) as {
      sub?: string;
      iss?: string;
      aud?: string | string[];
      role?: string;
      exp?: number;
      nbf?: number;
    };
    if (
      header.alg !== "RS256" ||
      payload.iss !== "doan1-identity" ||
      !payload.sub ||
      !(
        payload.aud === "doan1-platform" ||
        payload.aud?.includes("doan1-platform")
      ) ||
      !["ADMIN", "PROVIDER", "CUSTOMER"].includes(payload.role ?? "") ||
      typeof payload.exp !== "number" ||
      (typeof payload.nbf === "number" && payload.nbf > Date.now() / 1000)
    )
      return null;
    const key = createPublicKey({
      key: Buffer.from(publicKeyBase64, "base64"),
      format: "der",
      type: "spki",
    });
    const valid = verify(
      "RSA-SHA256",
      Buffer.from(`${encodedHeader}.${encodedPayload}`),
      key,
      Buffer.from(encodedSignature, "base64url"),
    );
    if (!valid) return null;
    return {
      role: payload.role as SessionRole,
      expired: payload.exp <= Math.floor(Date.now() / 1000),
    };
  } catch {
    return null;
  }
}
