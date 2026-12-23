"use client";

import { useEffect } from "react";
import { Button } from "@/components/ui/Button";

export default function ErrorPage({ error, retry }: { error: unknown; retry: () => void }) {
  useEffect(() => console.error(error), [error]);
  return (
    <div className="space-y-4" role="alert">
      <h1 className="text-2xl font-semibold">Algo deu errado</h1>
      <p className="text-sm text-slate-700">A página encontrou um erro inesperado. Os dados importados não foram afetados.</p>
      <Button variant="secondary" onClick={() => retry()}>
        Tentar novamente
      </Button>
    </div>
  );
}
