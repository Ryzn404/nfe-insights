"use client";

import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { formatCents, formatCompactCents, formatCount, formatMonth } from "@/lib/format";
import type { DashboardResponse } from "@/lib/types";

const BAR = "#0f766e"; // teal-700, mesma cor de ação do app
const AXIS = "#475569"; // slate-600, contraste >= 4.5:1 no branco
const GRID = "#e2e8f0"; // slate-200

export function MonthlyChart({ data }: { data: DashboardResponse["monthly"] }) {
  const rows = data.map((m) => ({ ...m, label: formatMonth(m.month) }));
  return (
    <figure>
      <div aria-hidden="true" className="h-64 w-full">
        <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 600, height: 256 }}>
          {/* A tabela abaixo é a versão acessível; o desenho não recebe foco. */}
          <BarChart accessibilityLayer={false} data={rows} margin={{ top: 8, right: 8, bottom: 0, left: 0 }}>
            <CartesianGrid vertical={false} stroke={GRID} />
            <XAxis dataKey="label" tick={{ fill: AXIS, fontSize: 12 }} tickLine={false} axisLine={{ stroke: GRID }} interval="preserveStartEnd" minTickGap={12} />
            <YAxis
              allowDecimals={false}
              tick={{ fill: AXIS, fontSize: 12 }}
              tickLine={false}
              axisLine={false}
              width="auto"
              tickFormatter={(v: number) => formatCompactCents(v)}
            />
            <Tooltip
              cursor={{ fill: "#f1f5f9" }}
              formatter={(value) => [formatCents(Number(value)), "Total"]}
              labelFormatter={(label) => String(label)}
            />
            <Bar dataKey="totalCents" fill={BAR} radius={[4, 4, 0, 0]} maxBarSize={48} isAnimationActive={false} />
          </BarChart>
        </ResponsiveContainer>
      </div>
      <figcaption className="sr-only">Total comprado por mês</figcaption>
      <table className="sr-only">
        <caption>Total comprado por mês</caption>
        <thead>
          <tr>
            <th scope="col">Mês</th>
            <th scope="col">Total</th>
            <th scope="col">Notas</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((r) => (
            <tr key={r.month}>
              <th scope="row">{r.label}</th>
              <td>{formatCents(r.totalCents)}</td>
              <td>{formatCount(r.invoiceCount)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
}
