import type { ServiceCategory } from "@/shared/model/catalog-types";

function isServiceCategory(value: unknown): value is ServiceCategory {
  if (!value || typeof value !== "object") return false;
  const category = value as Record<string, unknown>;
  return (
    typeof category.id === "string" &&
    typeof category.name === "string" &&
    typeof category.description === "string" &&
    typeof category.active === "boolean"
  );
}

export async function fetchServiceCatalog(id: string) {
  const gatewayUrl = process.env.API_GATEWAY_URL ?? "http://localhost:8080";
  const response = await fetch(new URL("/api/catalog/categories", gatewayUrl), {
    cache: "no-store",
  });
  if (!response.ok) {
    throw new Error(`Không tải được danh mục dịch vụ (${response.status}).`);
  }
  const payload: unknown = await response.json();
  if (!Array.isArray(payload) || !payload.every(isServiceCategory)) {
    throw new Error("Danh mục dịch vụ trả về dữ liệu không hợp lệ.");
  }
  const categories = payload.filter((item) => item.active);
  const category = categories.find((item) => item.id === id);
  return category ? { category, categories } : undefined;
}
