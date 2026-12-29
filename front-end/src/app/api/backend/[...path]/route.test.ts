import { afterEach, describe, expect, it, vi } from "vitest";
import { NextRequest } from "next/server";
import { DELETE } from "./route";

function archivePackage() {
  return DELETE(
    new NextRequest("http://localhost/api/backend/provider/packages/p1?expectedVersion=0", {
      method: "DELETE",
    }),
    { params: Promise.resolve({ path: ["provider", "packages", "p1"] }) },
  );
}

describe("backend proxy", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("preserves an empty 204 and the package version on archive", async () => {
    const gateway = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", gateway);

    const response = await archivePackage();

    expect(response.status).toBe(204);
    expect(response.body).toBeNull();
    expect(gateway.mock.calls[0][0].search).toBe("?expectedVersion=0");
    expect(gateway.mock.calls[0][1].method).toBe("DELETE");
  });

  it("preserves the gateway error body on a version conflict", async () => {
    const problem = { detail: "Phiên bản gói đã thay đổi." };
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json(problem, { status: 409 })));

    const response = await archivePackage();

    expect(response.status).toBe(409);
    expect(response.headers.get("content-type")).toContain("application/json");
    await expect(response.json()).resolves.toEqual(problem);
  });
});
