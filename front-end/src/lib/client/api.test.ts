import { afterEach, describe, expect, it, vi } from "vitest";
import { apiRequest } from "@/lib/client/api";

describe("apiRequest validation errors", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("preserves backend field validation messages and response status", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn().mockResolvedValue({
        ok: false,
        status: 400,
        text: async () =>
          JSON.stringify({
            errors: {
              fullName: "Tên không được để trống",
              address: ["Địa chỉ quá dài"],
            },
          }),
      }),
    );

    await expect(
      apiRequest("admin/providers", { method: "POST", body: "{}" }),
    ).rejects.toMatchObject({
      status: 400,
      fieldErrors: {
        fullName: "Tên không được để trống",
        address: "Địa chỉ quá dài",
      },
      message: "Tên không được để trống\nĐịa chỉ quá dài",
    });
  });

  it("shows a safe gateway error and request id when Problem Details are unavailable", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn().mockResolvedValue({
        ok: false,
        status: 500,
        text: async () =>
          JSON.stringify({
            status: 500,
            error: "Internal Server Error",
            requestId: "e6b687b7-502",
          }),
      }),
    );

    await expect(
      apiRequest("provider/profile/image", { method: "POST" }),
    ).rejects.toMatchObject({
      status: 500,
      message: "Máy chủ gặp lỗi (HTTP 500, mã yêu cầu e6b687b7-502).",
    });
  });

  it("does not override the browser boundary for multipart upload bodies", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      text: async () =>
        JSON.stringify({ imageUrl: "https://images.example.com/avatar" }),
    });
    vi.stubGlobal("fetch", fetchMock);
    const body = new FormData();
    body.append(
      "file",
      new File(["image"], "avatar.png", { type: "image/png" }),
    );

    await apiRequest("customer/profile/avatar", { method: "POST", body });

    const request = fetchMock.mock.calls[0][1] as RequestInit;
    expect(new Headers(request.headers).has("content-type")).toBe(false);
    expect(request.body).toBe(body);
  });
});
