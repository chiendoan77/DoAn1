import { describe, expect, it } from "vitest";
import { NextRequest } from "next/server";
import { GET } from "@/app/api/session/route";

describe("session status route", () => {
  it("reports no session without exposing credentials when cookies are absent", async () => {
    const response = await GET(new NextRequest("http://localhost/api/session"));

    expect(response.status).toBe(200);
    await expect(response.json()).resolves.toEqual({ hasSession: false });
    expect(response.headers.get("cache-control")).toBe("no-store");
  });

  it("reports cookie presence without returning cookie values", async () => {
    const request = new NextRequest("http://localhost/api/session");
    request.cookies.set("nhatot_session", "test-access");

    const response = await GET(request);

    expect(await response.json()).toEqual({ hasSession: true });
    expect(response.headers.get("cache-control")).toBe("no-store");
  });
});
