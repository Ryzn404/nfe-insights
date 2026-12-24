"use client";

import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useSearchParams } from "next/navigation";
import { useRef, useState } from "react";
import { RUNNING_IMPORT_REFRESH, RunningImportNotice } from "@/components/import/RunningImportNotice";
import { InvoiceTable } from "@/components/invoices/InvoiceTable";
import { Pagination } from "@/components/invoices/Pagination";
import { Button } from "@/components/ui/Button";
import { ErrorAlert } from "@/components/ui/ErrorAlert";
import { apiGet } from "@/lib/api";
import { filtersFromSearchParams, filtersToQuery, LIST_FILTERS, MAX_QUERY, replaceQuery } from "@/lib/filters";
import type { InvoicePage } from "@/lib/types";

const PAGE_SIZE = 20;
/** Maior página que a API aceita (int do Java), para uma URL editada à mão. */
const MAX_PAGE = 2_147_483_647;

export function InvoiceListScreen() {
  const searchParams = useSearchParams();
  const filters = filtersFromSearchParams(new URLSearchParams(searchParams.toString()), LIST_FILTERS);
  // Na URL a página é 1-based; a API usa índice zero-based.
  const urlPage = Math.min(MAX_PAGE, Math.max(1, Number.parseInt(searchParams.get("page") ?? "1", 10) || 1));
  const page = urlPage - 1;

  // O campo guarda um rascunho, mas é ressincronizado quando o `q` da URL muda
  // (ajuste de estado durante a renderização, sem efeito).
  const urlQ = filters.q ?? "";
  const [draft, setDraft] = useState(urlQ);
  const [syncedQ, setSyncedQ] = useState(urlQ);
  if (syncedQ !== urlQ) {
    setSyncedQ(urlQ);
    setDraft(urlQ);
  }
  const searchRef = useRef<HTMLInputElement>(null);

  const list = useQuery({
    queryKey: ["invoices", filters, page],
    queryFn: () => apiGet<InvoicePage>("/api/invoices", { ...filters, page, size: PAGE_SIZE }),
    placeholderData: keepPreviousData,
    staleTime: 0,
    refetchInterval: (q) => (q.state.data?.runningImportId ? RUNNING_IMPORT_REFRESH : false),
  });

  function listQuery(nextFilters: typeof filters, nextPage: number) {
    const params = new URLSearchParams(filtersToQuery(nextFilters));
    if (nextPage > 0) params.set("page", String(nextPage + 1));
    return params.toString();
  }

  function go(nextFilters: typeof filters, nextPage: number) {
    replaceQuery(listQuery(nextFilters, nextPage));
  }

  function submit(e: React.FormEvent) {
    e.preventDefault();
    go({ ...filters, q: draft.trim() || undefined }, 0);
  }

  function clear() {
    setDraft("");
    searchRef.current?.focus();
    go({ ...filters, q: undefined }, 0);
  }

  const data = list.data;
  const runningImport = data?.runningImportId;
  // Uma lista vazia guardada pode ser de antes da importação: só vale depois de conferida.
  const loading = !data || (data.totalElements === 0 && list.isFetching && !runningImport);
  // Durante uma importação a lista se atualiza sozinha: piscar a cada vez atrapalharia a leitura.
  const updating = list.isFetching && (!runningImport || list.isPlaceholderData);
  const pageExists = !data || data.totalPages === 0 || data.page < data.totalPages;

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-semibold">Notas</h1>

      <form role="search" onSubmit={submit} className="flex flex-wrap items-end gap-2">
        <div className="min-w-0 flex-1 basis-64">
          <label htmlFor="busca" className="mb-1 block text-sm font-medium text-slate-700">
            Buscar por emitente, CNPJ, número, chave ou produto
          </label>
          <input
            id="busca"
            ref={searchRef}
            type="search"
            maxLength={MAX_QUERY}
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            className="w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700"
          />
        </div>
        <Button type="submit">Buscar</Button>
        {(filters.q || draft) && (
          <Button variant="ghost" onClick={clear}>
            Limpar
          </Button>
        )}
      </form>

      {list.isError && !data ? (
        <ErrorAlert onRetry={() => list.refetch()}>{list.error.message}</ErrorAlert>
      ) : loading ? (
        <div aria-busy="true" className="space-y-2">
          <p role="status" className="sr-only">Carregando notas…</p>
          {Array.from({ length: 6 }, (_, i) => (
            <div key={i} className="h-12 animate-pulse rounded-md bg-slate-200" />
          ))}
        </div>
      ) : (
        <div aria-busy={updating} className={`space-y-4 ${updating ? "opacity-85" : ""}`}>
          {runningImport && <RunningImportNotice id={runningImport} />}
          {list.isError && (
            <ErrorAlert onRetry={() => list.refetch()} retrying={list.isFetching}>
              A lista abaixo é da última consulta. {list.error.message}
            </ErrorAlert>
          )}
          {!pageExists ? (
            <div className="rounded-md border border-slate-200 bg-white p-4 text-sm">
              <p>Esta página não existe.</p>
              <Button variant="secondary" className="mt-3" onClick={() => go(filters, data.totalPages - 1)}>
                Ir para a última página
              </Button>
            </div>
          ) : (
            <InvoiceTable invoices={data.content} query={listQuery(filters, page)} />
          )}
          {pageExists && data.totalElements > 0 && (
            <Pagination
              page={data.page}
              totalPages={data.totalPages}
              totalElements={data.totalElements}
              onPageChange={(p) => go(filters, p)}
            />
          )}
        </div>
      )}
    </div>
  );
}
