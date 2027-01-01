import { NextRequest, NextResponse } from "next/server";
import { clientForwardedHeaders } from "@/lib/server/client-ip";

const accessCookie = "nhatot_session";
const refreshCookie = "nhatot_refresh";

function safeDecode(value: string): string {
  try {
    return decodeURIComponent(value);
  } catch {
    return value;
  }
}

export async function GET(request: NextRequest) {
  const hasSession = Boolean(
    request.cookies.get(accessCookie)?.value ||
    request.cookies.get(refreshCookie)?.value,
  );
  return NextResponse.json(
    { hasSession },
    {
      headers: { "cache-control": "no-store" },
    },
  );
}

export async function DELETE(request: Request) {
  const refreshToken = request.headers
    .get("cookie")
    ?.match(/(?:^|;\s*)nhatot_refresh=([^;]+)/)?.[1];
  if (!refreshToken) {
    const response = NextResponse.json({ signedOut: true });
    response.cookies.delete("nhatot_session");
    response.cookies.delete("nhatot_refresh");
    return response;
  }

  const gatewayUrl = process.env.API_GATEWAY_URL ?? "http://localhost:8080";
  let status = 200;
  try {
    const upstream = await fetch(new URL("/api/auth/logout", gatewayUrl), {
      method: "POST",
      headers: {
        "content-type": "application/json",
        ...clientForwardedHeaders(request.headers),
      },
      body: JSON.stringify({ refreshToken: safeDecode(refreshToken) }),
      cache: "no-store",
    });
    status = upstream.status;
  } catch {
    status = 503;
  }
  const response = NextResponse.json(
    { signedOut: true, serverRevocationStatus: status },
    { status: 200 },
  );
  response.cookies.delete("nhatot_session");
  response.cookies.delete("nhatot_refresh");
  return response;
}
