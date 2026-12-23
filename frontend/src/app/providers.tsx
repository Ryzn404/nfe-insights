"use client";

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { useState, type ReactNode } from "react";

/**
 * No modo padrão, consultas e envios feitos sem internet esperam para sempre, sem aviso. Com "always" eles falham na
 * hora, a tela explica o motivo e as consultas se repetem quando a conexão volta.
 */
const networkMode = "always";

export function Providers({ children }: { children: ReactNode }) {
  const [client] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: { networkMode, refetchOnReconnect: true, staleTime: 30_000, retry: 1, refetchOnWindowFocus: false },
          mutations: { networkMode },
        },
      }),
  );
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}
