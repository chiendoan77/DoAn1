import { afterEach, describe, expect, it, vi } from "vitest";
import { generateKeyPairSync, sign } from "node:crypto";
import { NextRequest } from "next/server";
import { proxy } from "@/proxy";
import {
  requiredRoleForPath,
  verifyAccessToken,
} from "@/lib/auth/verified-session";

const { publicKey, privateKey } = generateKeyPairSync("rsa", {
  modulusLength: 2048,
});
const publicKeyBase64 = publicKey
  .export({ type: "spki", format: "der" })
  .toString("base64");

function token(role: string, expiresAt = Math.floor(Date.now() / 1000) + 300) {
  const header = Buffer.from(
    JSON.stringify({ alg: "RS256", typ: "JWT" }),
  ).toString("base64url");
  const payload = Buffer.from(
    JSON.stringify({
      sub: "account-1",
      iss: "doan1-identity",
      aud: ["doan1-platform"],
      role,
      exp: expiresAt,
    }),
  ).toString("base64url");
  const signingInput = `${header}.${payload}`;
  const signature = sign(
    "RSA-SHA256",
    Buffer.from(signingInput),
    privateKey,
  ).toString("base64url");
  return `${signingInput}.${signature}`;
}

describe("server route access guard", () => {
  afterEach(() => vi.unstubAllEnvs());

  it("requires ADMIN, PROVIDER, or an authenticated account for protected route groups", () => {
    expect(requiredRoleForPath("/admin/accounts")).toBe("ADMIN");
    expect(requiredRoleForPath("/provider-dashboard/profile")).toBe("PROVIDER");
    expect(requiredRoleForPath("/provider/profile")).toBe("PROVIDER");
    expect(requiredRoleForPath("/history")).toBe("AUTHENTICATED");
    expect(requiredRoleForPath("/services/cleaning")).toBeNull();
  });

  it("accepts only signed RS256 tokens from the configured issuer and audience", () => {
    const valid = verifyAccessToken(token("ADMIN"), publicKeyBase64);
    expect(valid).toMatchObject({ role: "ADMIN", expired: false });
    const signed = token("ADMIN").split(".");
    signed[2] = `${signed[2][0] === "A" ? "B" : "A"}${signed[2].slice(1)}`;
    expect(verifyAccessToken(signed.join("."), publicKeyBase64)).toBeNull();
  });

  it("redirects unauthenticated and wrong-role requests before rendering protected pages", async () => {
    vi.stubEnv("JWT_PUBLIC_KEY_BASE64", publicKeyBase64);

    const anonymous = await proxy(
      new NextRequest("http://localhost/admin/accounts"),
    );
    expect(anonymous.headers.get("location")).toContain(
      "/login?next=%2Fadmin%2Faccounts",
    );

    const customerRequest = new NextRequest("http://localhost/admin/accounts");
    customerRequest.cookies.set("nhatot_session", token("CUSTOMER"));
    const wrongRole = await proxy(customerRequest);
    expect(wrongRole.headers.get("location")).toBe("http://localhost/");
  });

  it("allows a correctly signed Admin token through to the protected route", async () => {
    vi.stubEnv("JWT_PUBLIC_KEY_BASE64", publicKeyBase64);
    const request = new NextRequest("http://localhost/admin/accounts");
    request.cookies.set("nhatot_session", token("ADMIN"));

    const response = await proxy(request);
    expect(response.headers.get("x-middleware-next")).toBe("1");
  });
});
