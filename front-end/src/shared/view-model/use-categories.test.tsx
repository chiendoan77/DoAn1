import { beforeEach, describe, expect, it, vi } from "vitest";
import { renderHook, waitFor } from "@testing-library/react";
import { apiRequest } from "@/lib/api";
import { useCategories } from "@/shared/view-model/use-categories";

vi.mock("@/lib/api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/api")>();
  return { ...actual, apiRequest: vi.fn() };
});

const request = vi.mocked(apiRequest);
const categories = [
  {
    id: "home-care",
    name: "Chăm sóc nhà cửa",
    description: "Dịch vụ nhà ở.",
    icon: "sparkles",
    active: true,
  },
];

describe("useCategories", () => {
  beforeEach(() => request.mockReset());

  it("loads the public category catalog", async () => {
    request.mockResolvedValueOnce(categories);
    const { result } = renderHook(() => useCategories());

    expect(result.current.loading).toBe(true);
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.categories).toEqual(categories);
    expect(request).toHaveBeenCalledWith("catalog/categories");
    expect(result.current.error).toBe("");
  });

  it("exposes a fetch error instead of silently showing an empty catalog", async () => {
    request.mockRejectedValueOnce(new Error("Catalog unavailable"));
    const { result } = renderHook(() => useCategories());

    await waitFor(() =>
      expect(result.current.error).toBe("Catalog unavailable"),
    );
    expect(result.current.categories).toEqual([]);
  });
});
