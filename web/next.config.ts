import type { NextConfig } from "next";
import { botHosts, modHosts } from "./src/lib/site";

const modOrigin = "https://genericskyblockmod.com";
const botOrigin = "https://bot.genericskyblockmod.com";
const modHostMatch = hostMatch(modHosts);
const botHostMatch = hostMatch(botHosts);
const botRoutes = [
  { publicPath: "/", internalPath: "/bot" },
  { publicPath: "/terms", internalPath: "/bot/terms" },
  { publicPath: "/privacy", internalPath: "/bot/privacy" },
];

function hostMatch(hosts: readonly string[]) {
  const pattern = hosts.map((host) => host.replaceAll(".", "\\.")).join("|");
  return [{ type: "host" as const, value: `(?:${pattern})` }];
}

const nextConfig: NextConfig = {
  agentRules: false,
  turbopack: { root: import.meta.dirname },
  output: "standalone",
  poweredByHeader: false,
  async rewrites() {
    return {
      beforeFiles: botRoutes.map(({ publicPath, internalPath }) => ({
        source: publicPath,
        destination: internalPath,
        has: botHostMatch,
      })),
      afterFiles: [],
      fallback: [],
    };
  },
  async redirects() {
    return [
      ...botRoutes.flatMap(({ publicPath, internalPath }) => [
        { source: internalPath, destination: publicPath, has: botHostMatch, permanent: true },
        { source: internalPath, destination: botOrigin + publicPath, has: modHostMatch, permanent: true },
      ]),
      { source: "/releases", destination: modOrigin + "/releases", has: botHostMatch, permanent: true },
    ];
  },
};

export default nextConfig;
