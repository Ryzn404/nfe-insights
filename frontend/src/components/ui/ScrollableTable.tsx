import type { ReactNode } from "react";

/**
 * Moldura de tabela que rola de lado em tela estreita. Recebe foco para o teclado também rolar: sem um link dentro, nem
 * todo navegador (o Safari, por exemplo) dá foco sozinho a uma área rolável.
 */
export function ScrollableTable({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div
      role="region"
      aria-label={label}
      tabIndex={0}
      className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700"
    >
      {children}
    </div>
  );
}
