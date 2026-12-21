"use client";

import { useRef } from "react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { Button } from "@/components/ui/Button";
import { filtersFromSearchParams, filtersToQuery, type Filters } from "@/lib/filters";
import { formatDocument } from "@/lib/format";
import type { FilterOptions } from "@/lib/types";

const fieldClass =
  "w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700";

export function FilterBar({ options }: { options?: FilterOptions }) {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const filters = filtersFromSearchParams(new URLSearchParams(searchParams.toString()));
  const firstFieldRef = useRef<HTMLInputElement>(null);
  const hasFilters = Object.keys(filters).length > 0;

  function update(patch: Partial<Filters>) {
    const next: Filters = { ...filters, ...patch };
    const query = filtersToQuery(next);
    router.replace(query ? `${pathname}?${query}` : pathname, { scroll: false });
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
        <input
          id="filtro-de"
          ref={firstFieldRef}
          type="date"
          className={fieldClass}
          value={filters.from ?? ""}
          min={options?.minDate ?? undefined}
          max={filters.to ?? options?.maxDate ?? undefined}
          onChange={(e) => update({ from: e.target.value })}
        />
      </div>
      <div>
        <label htmlFor="filtro-ate" className="mb-1 block text-sm font-medium text-slate-700">Até</label>
        <input
          id="filtro-ate"
          type="date"
          className={fieldClass}
          value={filters.to ?? ""}
          min={filters.from ?? options?.minDate ?? undefined}
          max={options?.maxDate ?? undefined}
          onChange={(e) => update({ to: e.target.value })}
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
            router.replace(pathname, { scroll: false });
          }}
        >
          Limpar
        </Button>
      </div>
    </form>
  );
}
