"use client";

import { useRef, useState, type ComponentProps } from "react";
import { useSearchParams } from "next/navigation";
import { Button } from "@/components/ui/Button";
import { DASHBOARD_FILTERS, filtersFromSearchParams, filtersToQuery, isCompleteDate, replaceQuery, type Filters } from "@/lib/filters";
import { formatDocument } from "@/lib/format";
import type { FilterOptions } from "@/lib/types";

const fieldClass =
  "w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700";

const LAST_DATE = "2099-12-31";

/**
 * O campo guarda o que a pessoa está digitando e só uma data completa vira filtro. Ligado direto à URL, ele era
 * reescrito a cada dígito do ano e perdia o resto da digitação.
 */
function DateField({ value, onCommit, ...props }: { value: string; onCommit: (value: string) => void } & Omit<ComponentProps<"input">, "value">) {
  const [draft, setDraft] = useState(value);
  const [synced, setSynced] = useState(value);
  if (synced !== value) {
    setSynced(value);
    setDraft(value);
  }

  function change(next: string) {
    setDraft(next);
    if (next === "" || isCompleteDate(next)) onCommit(next);
  }

  function finish() {
    if (draft === "" || isCompleteDate(draft)) return;
    const full = draft.replace(/^00(?=\d\d-)/, "20"); // "26" no ano chega como 0026
    if (isCompleteDate(full)) change(full);
    else setDraft(value);
  }

  return (
    <input
      {...props}
      type="date"
      className={fieldClass}
      value={draft}
      onChange={(e) => change(e.target.value)}
      onBlur={finish}
      onKeyDown={(e) => {
        if (e.key === "Enter") finish();
      }}
    />
  );
}

export function FilterBar({ options }: { options?: FilterOptions }) {
  const searchParams = useSearchParams();
  const filters = filtersFromSearchParams(new URLSearchParams(searchParams.toString()), DASHBOARD_FILTERS);
  const firstFieldRef = useRef<HTMLInputElement>(null);
  const hasFilters = Object.keys(filters).length > 0;

  /** Parte da URL do momento, não da última renderização: dois filtros trocados em seguida perdiam o primeiro. */
  function update(patch: Partial<Filters>) {
    const current = filtersFromSearchParams(new URLSearchParams(window.location.search), DASHBOARD_FILTERS);
    replaceQuery(filtersToQuery({ ...current, ...patch }));
  }

  return (
    <form
      role="search"
      aria-label="Filtros do painel"
      onSubmit={(e) => e.preventDefault()}
      className="grid grid-cols-2 gap-3 rounded-lg border border-slate-200 bg-white p-4 shadow-sm md:grid-cols-[repeat(4,minmax(0,1fr))_auto] md:items-end"
    >
      <div>
        <label htmlFor="filtro-de" className="mb-1 block text-sm font-medium text-slate-700">De</label>
        <DateField
          id="filtro-de"
          ref={firstFieldRef}
          value={filters.from ?? ""}
          min={options?.minDate ?? undefined}
          max={filters.to ?? options?.maxDate ?? LAST_DATE}
          onCommit={(from) => update({ from })}
        />
      </div>
      <div>
        <label htmlFor="filtro-ate" className="mb-1 block text-sm font-medium text-slate-700">Até</label>
        <DateField
          id="filtro-ate"
          value={filters.to ?? ""}
          min={filters.from ?? options?.minDate ?? undefined}
          max={options?.maxDate ?? LAST_DATE}
          onCommit={(to) => update({ to })}
        />
      </div>
      <div className="col-span-2 md:col-span-1">
        <label htmlFor="filtro-fornecedor" className="mb-1 block text-sm font-medium text-slate-700">Fornecedor</label>
        <select
          id="filtro-fornecedor"
          className={fieldClass}
          value={filters.issuer ?? ""}
          onChange={(e) => update({ issuer: e.target.value })}
        >
          <option value="">Todos</option>
          {filters.issuer && !options?.suppliers.some((s) => s.document === filters.issuer) && (
            <option value={filters.issuer}>{formatDocument(filters.issuer)}</option>
          )}
          {options?.suppliers.map((s) => (
            <option key={s.document} value={s.document}>
              {s.name} ({formatDocument(s.document)})
            </option>
          ))}
        </select>
      </div>
      <div>
        <label htmlFor="filtro-uf" className="mb-1 block text-sm font-medium text-slate-700">UF</label>
        <select id="filtro-uf" className={fieldClass} value={filters.uf ?? ""} onChange={(e) => update({ uf: e.target.value })}>
          <option value="">Todas</option>
          {filters.uf && !options?.ufs.includes(filters.uf) && <option value={filters.uf}>{filters.uf}</option>}
          {options?.ufs.map((uf) => (
            <option key={uf} value={uf}>{uf}</option>
          ))}
        </select>
      </div>
      <div className="col-span-2 md:col-span-1">
        <Button
          variant="secondary"
          className="w-full"
          disabled={!hasFilters}
          onClick={() => {
            // "Limpar" fica desabilitado depois do clique; o foco vai para o primeiro campo.
            firstFieldRef.current?.focus();
            replaceQuery("");
          }}
        >
          Limpar
        </Button>
      </div>
    </form>
  );
}
