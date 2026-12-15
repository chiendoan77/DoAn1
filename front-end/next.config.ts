import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  /* config options here */
  output: "standalone",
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
