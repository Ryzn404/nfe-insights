import { formatCents } from "@/lib/format";
import type { DashboardResponse } from "@/lib/types";
import { ProportionBar } from "./ProportionBar";

export function CfopChart({ cfops }: { cfops: DashboardResponse["cfops"] }) {
  if (cfops.length === 0) return <p className="py-4 text-sm text-slate-600">Sem dados para os filtros atuais.</p>;
  const sorted = [...cfops].sort((a, b) => b.totalCents - a.totalCents);
  const max = sorted[0].totalCents;
  return (
    <ul aria-label="Valor por CFOP" className="space-y-3">
      {sorted.map((c) => (
        <li key={c.cfop}>
          <div className="flex items-baseline justify-between gap-3 text-sm">
            <span className="min-w-0 text-slate-900">
              <span className="font-medium tabular">{c.cfop}</span>
              {c.description && <span className="text-slate-600"> · {c.description}</span>}
            </span>
            <span className="shrink-0 font-medium tabular text-slate-900">{formatCents(c.totalCents)}</span>
          </div>
          <div className="mt-1">
            <ProportionBar ratio={max > 0 ? c.totalCents / max : 0} />
          </div>
        </li>
      ))}
    </ul>
  );
}
