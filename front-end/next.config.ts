import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  /* config options here */
  output: "standalone",
  cacheComponents: true,
  partialPrefetching: true,
  async rewrites() {
    const gateway =
      process.env.API_GATEWAY_URL ??
      (process.env.NODE_ENV === "development"
        ? "http://localhost:8080"
        : "http://api-gateway:8080");
    const path = "/api/admin/backups/ws";
    return [{ source: path, destination: gateway + path }];
  },
  async redirects() {
    return [
      {
        source: "/provider/:path*",
        destination: "/provider-dashboard/:path*",
        permanent: true,
      },
    ];
  },
};

export default nextConfig;
