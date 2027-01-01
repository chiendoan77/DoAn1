import { afterEach, describe, expect, it, vi } from "vitest";
import { fetchServiceCatalog } from "@/lib/server/catalog";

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
  {
    id: "repair",
    name: "Sửa chữa",
    description: "Sửa chữa tại nhà.",
    active: true,
  },
];

describe("dynamic service category route lookup", () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.unstubAllGlobals();
  });

  it("resolves the route and active navigation links with one request", async () => {
    vi.stubEnv("API_GATEWAY_URL", "http://gateway.test");
    const fetchMock = vi
      .fn()
      .mockResolvedValue(
        new Response(JSON.stringify(responseCategories), { status: 200 }),
      );
    vi.stubGlobal("fetch", fetchMock);

    await expect(fetchServiceCatalog("home-care")).resolves.toEqual({
      category: responseCategories[0],
      categories: [responseCategories[0], responseCategories[2]],
    });
    expect(fetchMock).toHaveBeenCalledTimes(1);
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
      fetchServiceCatalog("inactive-service"),
    ).resolves.toBeUndefined();
    await expect(fetchServiceCatalog("missing")).resolves.toBeUndefined();
  });
});
