import { expect, it, vi } from "vitest";
import { apiRequest } from "@/lib/client/api";
import { findProviders } from "./service-providers";

vi.mock("@/lib/client/api", () => ({ apiRequest: vi.fn() }));

const filters = {
  service: "cleaning",
  page: 2,
  search: "  ",
  minimumRating: "",
  sort: "rating",
};

it("uses the category listing when no filters are active", async () => {
  await findProviders(filters);
  expect(apiRequest).toHaveBeenLastCalledWith(
    "services/cleaning/providers/page?page=2&limit=12",
  );
});

it("preserves Vietnamese search text, rating, sorting and pagination in the search query", async () => {
  await findProviders({
    ...filters,
    search: "  Hà Nội & Huế  ",
    minimumRating: "4.5",
    sort: "reviews",
  });
  const [path, query] = vi.mocked(apiRequest).mock.lastCall![0].split("?");
  expect(path).toBe("services/providers/search");
  expect(Object.fromEntries(new URLSearchParams(query))).toEqual({
    categoryId: "cleaning",
    page: "2",
    limit: "12",
    q: "Hà Nội & Huế",
    minRating: "4.5",
    sort: "reviews",
  });
});
