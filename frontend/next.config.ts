import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // O `next dev` não deve criar nem atualizar o AGENTS.md.
  agentRules: false,
  experimental: { agentUpgrade: false },
  // A imagem Docker define NEXT_OUTPUT=standalone: server.js + só as dependências usadas.
  output: process.env.NEXT_OUTPUT === "standalone" ? "standalone" : undefined,
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
