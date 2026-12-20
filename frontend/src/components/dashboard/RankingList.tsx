import { formatCents } from "@/lib/format";
import { ProportionBar } from "./ProportionBar";

export type RankingItem = {
  key: string;
  label: string;
  /** Texto secundário (ex.: "9 notas · SP"). */
  detail?: string;
  totalCents: number;
};

export function RankingList({ label, items }: { label: string; items: RankingItem[] }) {
  if (items.length === 0) {
    return <p className="py-4 text-sm text-slate-600">Sem dados para os filtros atuais.</p>;
  }
  const sorted = [...items].sort((a, b) => b.totalCents - a.totalCents);
  const max = sorted[0].totalCents;
  return (
    <ol aria-label={label} className="space-y-3">
      {sorted.map((item) => (
        <li key={item.key}>
          <div className="flex items-baseline justify-between gap-3">
            <span data-testid="ranking-label" className="min-w-0 truncate text-sm font-medium text-slate-900" title={item.label}>
              {item.label}
            </span>
            <span className="shrink-0 text-sm font-medium tabular text-slate-900">{formatCents(item.totalCents)}</span>
          </div>
          {item.detail && <p className="text-xs text-slate-600">{item.detail}</p>}
          <div className="mt-1">
            <ProportionBar ratio={max > 0 ? item.totalCents / max : 0} testId="ranking-bar" />
          </div>
        </li>
      ))}
    </ol>
  );
}
