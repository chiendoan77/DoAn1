function normalizeSearchValue(value: string) {
  return value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLocaleLowerCase("vi");
}

export function matchesAdminSearch(
  query: string,
  ...values: Array<string | number | null | undefined>
) {
  const normalizedQuery = normalizeSearchValue(query.trim());
  if (!normalizedQuery) return true;
  return normalizeSearchValue(
    values.filter((value) => value !== null && value !== undefined).join(" "),
  ).includes(normalizedQuery);
}
