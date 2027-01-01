/**
 * Headers that tell the API Gateway which end user a BFF request is made for.
 *
 * The Gateway rate-limits `/api/auth/**` per client and trusts the LAST `X-Forwarded-For` value.
 * Behind nginx that value is the browser address nginx appended; we forward exactly that one and
 * never the (spoofable) values before it. Without a proxy header we send nothing, and the Gateway
 * falls back to the socket address (fine for local development).
 */
export function clientForwardedHeaders(
  headers: Headers,
): Record<string, string> {
  const forwarded = headers
    .get("x-forwarded-for")
    ?.split(",")
    .map((part) => part.trim())
    .filter(Boolean)
    .pop();
  const address = forwarded ?? headers.get("x-real-ip")?.trim();
  return address ? { "x-forwarded-for": address.slice(0, 64) } : {};
}
