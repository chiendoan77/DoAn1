import { NextRequest, NextResponse } from "next/server";
import { clientForwardedHeaders } from "@/lib/server/client-ip";
import { rotateRefreshToken } from "@/lib/server/refresh-coordinator";
import {
  requiredRoleForPath,
  type SessionRole,
  verifyAccessToken,
} from "@/lib/server/verified-session";
import { homeForRole } from "@/shared/utils/dashboard-links";

const accessCookie = "nhatot_session";
const refreshCookie = "nhatot_refresh";

export async function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  const isHome = pathname === "/";
  const requiredRole = requiredRoleForPath(pathname);
  if (!isHome && !requiredRole) return NextResponse.next();

  const accessToken = request.cookies.get(accessCookie)?.value;
  const refreshToken = request.cookies.get(refreshCookie)?.value;

  function signedOut() {
    const response = isHome
      ? NextResponse.next()
      : NextResponse.redirect(
          new URL(
            `/login?next=${encodeURIComponent(pathname + search)}`,
            request.url,
          ),
        );
    if (accessToken) response.cookies.delete(accessCookie);
    if (refreshToken) response.cookies.delete(refreshCookie);
    return response;
  }

  function unavailable(message: string) {
    return isHome
      ? NextResponse.next()
      : NextResponse.json({ message }, { status: 503 });
  }

  function routeSession(role: SessionRole) {
    const isDashboardRoot =
      pathname === "/admin" ||
      pathname === "/provider-dashboard" ||
      pathname === "/provider";
    if (
      requiredRole === "AUTHENTICATED" ||
      (role === requiredRole && !isDashboardRoot)
    )
      return NextResponse.next();
    const home = homeForRole(role);
    if (isHome && home === "/") return NextResponse.next();
    return NextResponse.redirect(new URL(home, request.url));
  }

  if (!accessToken && !refreshToken) return signedOut();
  const publicKey = process.env.JWT_PUBLIC_KEY_BASE64;
  if (!publicKey)
    return unavailable("Máy chủ chưa cấu hình xác minh phiên đăng nhập.");
  let session = accessToken ? verifyAccessToken(accessToken, publicKey) : null;

  if ((!session || session.expired) && refreshToken) {
    try {
      const result = await rotateRefreshToken(
        refreshToken,
        process.env.API_GATEWAY_URL ?? "http://localhost:8080",
        clientForwardedHeaders(request.headers),
      );
      if (
        result.ok &&
        result.tokens.accessToken &&
        result.tokens.expiresIn &&
        result.tokens.refreshToken &&
        result.tokens.refreshExpiresIn
      ) {
        session = verifyAccessToken(result.tokens.accessToken, publicKey);
        if (session && !session.expired) {
          const response = routeSession(session.role);
          const options = {
            httpOnly: true,
            secure: process.env.NODE_ENV === "production",
            sameSite: "lax" as const,
            path: "/",
          };
          response.cookies.set(accessCookie, result.tokens.accessToken, {
            ...options,
            maxAge: result.tokens.expiresIn,
          });
          response.cookies.set(refreshCookie, result.tokens.refreshToken, {
            ...options,
            maxAge: result.tokens.refreshExpiresIn,
          });
          return response;
        }
      } else if (!result.ok && result.status !== 401) {
        return unavailable("Không thể xác minh phiên đăng nhập lúc này.");
      }
    } catch {
      return unavailable("Không thể kết nối dịch vụ xác minh phiên.");
    }
  }

  if (!session || session.expired) return signedOut();
  return routeSession(session.role);
}

export const config = {
  matcher: [
    "/",
    "/admin/:path*",
    "/provider-dashboard/:path*",
    "/provider/:path*",
    "/history/:path*",
    "/account/:path*",
  ],
};
