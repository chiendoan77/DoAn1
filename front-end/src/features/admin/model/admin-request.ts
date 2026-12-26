export function requestStatus(error: unknown): number | undefined {
  if (!error || typeof error !== "object" || !("status" in error))
    return undefined;
  return typeof error.status === "number" ? error.status : undefined;
}

export function requestFieldErrors(error: unknown): Record<string, string> {
  if (!error || typeof error !== "object" || !("fieldErrors" in error))
    return {};
  const fieldErrors = error.fieldErrors;
  if (!fieldErrors || typeof fieldErrors !== "object") return {};
  return Object.fromEntries(
    Object.entries(fieldErrors).filter(
      (entry): entry is [string, string] => typeof entry[1] === "string",
    ),
  );
}

export function errorMessage(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}
