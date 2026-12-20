import { Card } from "@/components/ui/Card";
import { formatBasisPoints, formatCents } from "@/lib/format";
import type { DashboardResponse } from "@/lib/types";

const count = new Intl.NumberFormat("pt-BR");

export function KpiCards({ summary }: { summary: DashboardResponse["summary"] }) {
  const kpis = [
    { label: "Total comprado", value: formatCents(summary.totalCents), hint: undefined },
    { label: "Notas", value: count.format(summary.invoiceCount), hint: undefined },
    { label: "Fornecedores", value: count.format(summary.supplierCount), hint: undefined },
    { label: "Impostos", value: formatCents(summary.taxCents), hint: "ICMS, ST, IPI, PIS e COFINS" },
    { label: "Carga tributária", value: formatBasisPoints(summary.taxBurdenBasisPoints), hint: "Impostos sobre o total" },
  ];
  return (
    <dl className="grid grid-cols-1 gap-3 min-[480px]:grid-cols-2 lg:grid-cols-5">
      {kpis.map((kpi) => (
        <Card key={kpi.label} className="p-4">
          <div>
            <dt className="text-sm text-slate-600">{kpi.label}</dt>
            <dd data-testid="kpi-value" className="mt-1 text-2xl font-semibold tabular text-slate-900">
              {kpi.value}
            </dd>
            {kpi.hint && <p className="mt-1 text-xs text-slate-600">{kpi.hint}</p>}
          </div>
        </Card>
      ))}
    </dl>
  );
}
