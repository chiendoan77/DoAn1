import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  /* config options here */
  cacheComponents: true,
  partialPrefetching: true,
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
