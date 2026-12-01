import { afterEach, describe, expect, it, vi } from "vitest";
import { apiRequest } from "@/lib/api";

describe("apiRequest validation errors", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("preserves backend field validation messages and response status", async () => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue({
      ok: false,
      status: 400,
      text: async () => JSON.stringify({ errors: { fullName: "Tên không được để trống", address: ["Địa chỉ quá dài"] } }),
    }));

    await expect(apiRequest("admin/providers", { method: "POST", body: "{}" })).rejects.toMatchObject({
      status: 400,
      fieldErrors: { fullName: "Tên không được để trống", address: "Địa chỉ quá dài" },
      message: "Tên không được để trống\nĐịa chỉ quá dài",
    });
  });
});
