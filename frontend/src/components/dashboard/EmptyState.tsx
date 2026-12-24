"use client";

import { useMutation } from "@tanstack/react-query";
import Link from "next/link";
import { Button, buttonClasses } from "@/components/ui/Button";
import { Card } from "@/components/ui/Card";
import { apiPost } from "@/lib/api";
import type { ImportJob } from "@/lib/types";
import { useYieldingRouter } from "@/lib/useYieldingRouter";

export function EmptyState() {
  const router = useYieldingRouter();
  const sample = useMutation({
    mutationFn: () => apiPost<ImportJob>("/api/imports/sample"),
  });

  // Quem navega é o mutate(): ele não chama de volta se a pessoa já saiu daqui.
  function load() {
    sample.mutate(undefined, { onSuccess: (job) => router.push(`/importar?job=${encodeURIComponent(job.id)}`) });
  }

  return (
    <Card className="mx-auto max-w-xl py-10 text-center">
      <h2 className="text-lg font-semibold">Nenhuma nota importada ainda</h2>
      <p className="mt-2 text-sm text-slate-600">
        Importe seus XMLs de NF-e (ou um ZIP) para ver gastos, fornecedores e impostos, ou carregue dados de exemplo para conhecer o painel.
      </p>
      <div className="mt-6 flex flex-wrap justify-center gap-3">
        <Link href="/importar" className={buttonClasses("primary")}>
          Importar notas
        </Link>
        <Button variant="secondary" onClick={load} disabled={sample.isPending}>
          {sample.isPending ? "Carregando…" : "Carregar exemplo"}
        </Button>
      </div>
      {sample.error && (
        <p role="alert" className="mt-4 text-sm text-red-800">{sample.error.message}</p>
      )}
    </Card>
  );
}
