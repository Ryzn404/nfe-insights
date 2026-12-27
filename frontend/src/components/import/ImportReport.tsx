"use client";

import Link from "next/link";
import { Badge, type BadgeTone } from "@/components/ui/Badge";
import { Card } from "@/components/ui/Card";
import { ScrollableTable } from "@/components/ui/ScrollableTable";
import { Tabs } from "@/components/ui/Tabs";
import { formatCount } from "@/lib/format";
import type { ImportFileResult, ImportJob, ImportOutcome } from "@/lib/types";

type Tab = "ALL" | ImportOutcome;

const outcomeLabel: Record<ImportOutcome, { text: string; tone: BadgeTone }> = {
  IMPORTED: { text: "Importada", tone: "success" },
  DUPLICATE: { text: "Duplicada", tone: "warning" },
  INVALID: { text: "Inválida", tone: "danger" },
};

function FilesTable({ rows }: { rows: ImportFileResult[] }) {
  return (
    <ScrollableTable label="Arquivos da importação">
      <table className="w-full min-w-[32rem] text-left text-sm">
        <thead className="border-b border-slate-200 bg-slate-50 text-slate-700">
          <tr>
            <th scope="col" className="px-4 py-2 font-medium">Arquivo</th>
            <th scope="col" className="px-4 py-2 font-medium">Situação</th>
            <th scope="col" className="px-4 py-2 font-medium">Detalhe</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {rows.length === 0 && (
            <tr>
              <td colSpan={3} className="px-4 py-6 text-center text-slate-600">
                Nenhum arquivo nesta situação.
              </td>
            </tr>
          )}
          {rows.map((f) => {
            const o = outcomeLabel[f.outcome];
            return (
              <tr key={f.index}>
                <td className="break-all px-4 py-2">
                  {f.outcome === "IMPORTED" && f.invoiceId != null ? (
                    <Link
                      href={`/notas/${f.invoiceId}`}
                      className="rounded text-teal-800 underline underline-offset-2 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700"
                    >
                      {f.fileName}
                    </Link>
                  ) : (
                    f.fileName
                  )}
                </td>
                <td className="px-4 py-2">
                  <Badge tone={o.tone}>{o.text}</Badge>
                </td>
                <td className="px-4 py-2 text-slate-700">{f.message ?? "—"}</td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </ScrollableTable>
  );
}

export function ImportReport({ job, files }: { job: ImportJob; files: ImportFileResult[] }) {
  const tabs: { id: Tab; label: string; count: number }[] = [
    { id: "ALL", label: "Todas", count: files.length },
    { id: "IMPORTED", label: "Importadas", count: job.importedCount },
    { id: "DUPLICATE", label: "Duplicadas", count: job.duplicateCount },
    { id: "INVALID", label: "Inválidas", count: job.invalidCount },
  ];

  return (
    <section aria-labelledby="relatorio-titulo" className="space-y-4">
      <h2 id="relatorio-titulo" className="text-lg font-semibold">
        Relatório da importação
      </h2>
      <dl className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <Card>
          <dt className="text-sm text-slate-600">Importadas</dt>
          <dd className="text-2xl font-semibold tabular-nums text-teal-800">{formatCount(job.importedCount)}</dd>
        </Card>
        <Card>
          <dt className="text-sm text-slate-600">Duplicadas</dt>
          <dd className="text-2xl font-semibold tabular-nums text-amber-800">{formatCount(job.duplicateCount)}</dd>
        </Card>
        <Card>
          <dt className="text-sm text-slate-600">Inválidas</dt>
          <dd className="text-2xl font-semibold tabular-nums text-red-700">{formatCount(job.invalidCount)}</dd>
        </Card>
      </dl>

      <Tabs
        label="Filtrar por situação"
        tabs={tabs.map((t) => ({
          id: t.id,
          label: `${t.label} (${formatCount(t.count)})`,
          panel: <FilesTable rows={t.id === "ALL" ? files : files.filter((f) => f.outcome === t.id)} />,
        }))}
      />
    </section>
  );
}
