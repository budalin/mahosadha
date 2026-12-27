import type { NextConfig } from "next";

const config: NextConfig = {
  output: "standalone",
  async rewrites() {
    const backend = process.env.BACKEND_ORIGIN ?? "http://localhost:8080";
    return [
      { source: "/api/v1/:path*", destination: `${backend}/api/v1/:path*` },
      { source: "/oauth2/:path*", destination: `${backend}/oauth2/:path*` },
      { source: "/login/oauth2/:path*", destination: `${backend}/login/oauth2/:path*` },
      { source: "/logout", destination: `${backend}/logout` },
      { source: "/v3/api-docs/:path*", destination: `${backend}/v3/api-docs/:path*` },
      { source: "/swagger-ui/:path*", destination: `${backend}/swagger-ui/:path*` }
    ];
  }
};
export default config;
