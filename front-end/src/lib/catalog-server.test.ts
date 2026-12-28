import { afterEach, describe, expect, it, vi } from "vitest";
import { fetchActiveCategory } from "@/lib/catalog-server";

const responseCategories = [
  {
    id: "home-care",
    name: "Chăm sóc nhà cửa",
    description: "Dịch vụ nhà ở.",
    active: true,
  },
  {
    id: "inactive-service",
    name: "Dịch vụ cũ",
    description: "Không còn công khai.",
    active: false,
  },
];

describe("dynamic service category route lookup", () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.unstubAllGlobals();
  });

  it("resolves an active category by its dynamic route slug", async () => {
    vi.stubEnv("API_GATEWAY_URL", "http://gateway.test");
    const fetchMock = vi
      .fn()
      .mockResolvedValue(
        new Response(JSON.stringify(responseCategories), { status: 200 }),
      );
    vi.stubGlobal("fetch", fetchMock);

    await expect(fetchActiveCategory("home-care")).resolves.toMatchObject({
      id: "home-care",
      active: true,
    });
    expect(fetchMock).toHaveBeenCalledWith(
      new URL("/api/catalog/categories", "http://gateway.test"),
      { cache: "no-store" },
    );
  });

  it("does not resolve inactive or unknown categories", async () => {
    vi.stubEnv("API_GATEWAY_URL", "http://gateway.test");
    vi.stubGlobal(
      "fetch",
      vi
        .fn()
        .mockImplementation(() =>
          Promise.resolve(
            new Response(JSON.stringify(responseCategories), { status: 200 }),
          ),
        ),
    );

    await expect(
      fetchActiveCategory("inactive-service"),
    ).resolves.toBeUndefined();
    await expect(fetchActiveCategory("missing")).resolves.toBeUndefined();
  });
});
