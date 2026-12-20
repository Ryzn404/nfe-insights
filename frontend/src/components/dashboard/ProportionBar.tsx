/** Barra decorativa: o valor correspondente sempre aparece em texto ao lado. */
export function ProportionBar({ ratio, testId }: { ratio: number; testId?: string }) {
  const pct = Math.max(0, Math.min(100, ratio * 100));
  return (
    <div aria-hidden="true" className="h-2 w-full rounded-full bg-slate-100">
      <div
        data-testid={testId}
        className="h-full rounded-full bg-teal-700"
        style={{ width: `${pct}%`, minWidth: pct > 0 ? "2px" : 0 }}
      />
    </div>
  );
}
