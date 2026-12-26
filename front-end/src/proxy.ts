import { NextRequest, NextResponse } from "next/server";
import { clientForwardedHeaders } from "@/lib/client-ip";
import { rotateRefreshToken } from "@/lib/refresh-coordinator";
import {
  requiredRoleForPath,
  verifyAccessToken,
} from "@/lib/auth/verified-session";

const accessCookie = "nhatot_session";
const refreshCookie = "nhatot_refresh";

export async function proxy(request: NextRequest) {
  const requiredRole = requiredRoleForPath(request.nextUrl.pathname);
  if (!requiredRole) return NextResponse.next();

  const login = () => {
    const next = `${request.nextUrl.pathname}${request.nextUrl.search}`;
    const response = NextResponse.redirect(
      new URL(`/login?next=${encodeURIComponent(next)}`, request.url),
    );
    response.cookies.delete(accessCookie);
    response.cookies.delete(refreshCookie);
    return response;
  };
  const accessToken = request.cookies.get(accessCookie)?.value;
  const refreshToken = request.cookies.get(refreshCookie)?.value;
  if (!accessToken && !refreshToken) return login();
  const publicKey = process.env.JWT_PUBLIC_KEY_BASE64;
  if (!publicKey)
    return NextResponse.json(
      { message: "Máy chủ chưa cấu hình xác minh phiên đăng nhập." },
      { status: 503 },
    );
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
          const response = NextResponse.next();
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
          return authorizeRole(
            session.role,
            requiredRole,
            response,
            request.url,
          );
        }
      } else if (!result.ok && result.status !== 401) {
        return NextResponse.json(
          { message: "Không thể xác minh phiên đăng nhập lúc này." },
          { status: 503 },
        );
      }
    } catch {
      return NextResponse.json(
        { message: "Không thể kết nối dịch vụ xác minh phiên." },
        { status: 503 },
      );
    }
  }

  if (!session || session.expired) return login();
  return authorizeRole(
    session.role,
    requiredRole,
    NextResponse.next(),
    request.url,
  );
}

function authorizeRole(
  role: string,
  requiredRole: string,
  response: NextResponse,
  requestUrl: string,
) {
  if (requiredRole === "AUTHENTICATED" || role === requiredRole)
    return response;
  return NextResponse.redirect(new URL("/", requestUrl));
}

export const config = {
  matcher: [
    "/admin/:path*",
    "/provider-dashboard/:path*",
    "/provider/:path*",
    "/history/:path*",
    "/account/:path*",
  ],
};
