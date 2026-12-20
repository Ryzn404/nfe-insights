import { formatBasisPoints, formatCents } from "@/lib/format";
import type { TaxAmounts } from "@/lib/types";
import { ProportionBar } from "./ProportionBar";

const rows: { key: keyof TaxAmounts; label: string }[] = [
  { key: "icmsCents", label: "ICMS" },
  { key: "icmsStCents", label: "ICMS-ST" },
  { key: "ipiCents", label: "IPI" },
  { key: "pisCents", label: "PIS" },
  { key: "cofinsCents", label: "COFINS" },
];

export function TaxBreakdown({ taxes, taxCents }: { taxes: TaxAmounts; taxCents: number }) {
  return (
    <div>
      <ul aria-label="Composição dos impostos" className="space-y-3">
        {rows.map(({ key, label }) => {
          const value = taxes[key];
          // Participação em pontos-base inteiros, sem ponto flutuante no valor exibido.
          const share = taxCents > 0 ? Math.round((value * 10000) / taxCents) : 0;
          return (
            <li key={key}>
              <div className="flex items-baseline justify-between gap-3 text-sm">
                <span className="font-medium text-slate-900">{label}</span>
                <span className="tabular text-slate-900">
                  {formatCents(value)} <span className="text-slate-600">({formatBasisPoints(share)})</span>
                </span>
              </div>
              <div className="mt-1">
                <ProportionBar ratio={taxCents > 0 ? value / taxCents : 0} />
              </div>
            </li>
          );
        })}
      </ul>
      <p className="mt-4 border-t border-slate-200 pt-3 text-sm text-slate-700">
        Tributos aproximados (vTotTrib):{" "}
        <span className="font-medium tabular text-slate-900">{formatCents(taxes.approximateTaxesCents)}</span>
        <span className="block text-xs text-slate-600">Estimativa informada na nota; não entra na soma acima.</span>
      </p>
    </div>
  );
}
