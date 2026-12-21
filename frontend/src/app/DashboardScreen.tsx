"use client";

import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useSearchParams } from "next/navigation";
import { CfopChart } from "@/components/dashboard/CfopChart";
import { EmptyState } from "@/components/dashboard/EmptyState";
import { FilterBar } from "@/components/dashboard/FilterBar";
import { KpiCards } from "@/components/dashboard/KpiCards";
import { MonthlyChart } from "@/components/dashboard/MonthlyChart";
import { RankingList } from "@/components/dashboard/RankingList";
import { TaxBreakdown } from "@/components/dashboard/TaxBreakdown";
import { Button, buttonClasses } from "@/components/ui/Button";
import { Card } from "@/components/ui/Card";
import { Tabs } from "@/components/ui/Tabs";
import { apiGet, apiUrl } from "@/lib/api";
import { filtersFromSearchParams, filtersToQuery } from "@/lib/filters";
import { formatDocument } from "@/lib/format";
import type { DashboardResponse, FilterOptions } from "@/lib/types";

function Section({ title, children, className = "" }: { title: string; children: React.ReactNode; className?: string }) {
  return (
    <Card className={className}>
      <h2 className="mb-4 text-base font-semibold">{title}</h2>
      {children}
    </Card>
  );
}

export function DashboardScreen() {
  const params = useSearchParams();
  const filters = filtersFromSearchParams(new URLSearchParams(params.toString()));
  const query = filtersToQuery(filters);
  const hasFilters = query !== "";

  const dashboard = useQuery({
    queryKey: ["dashboard", filters],
    queryFn: () => apiGet<DashboardResponse>("/api/dashboard", filters),
    placeholderData: keepPreviousData,
    staleTime: 0,
  });
  const options = useQuery({
    queryKey: ["filters"],
    queryFn: () => apiGet<FilterOptions>("/api/filters"),
    staleTime: 0,
  });

  const data = dashboard.data;
  const exportHref = apiUrl("/api/export.xlsx") + (query ? `?${query}` : "");

  if (dashboard.isError && !data) {
    return (
      <div className="space-y-4">
        <h1 className="text-2xl font-semibold">Painel</h1>
        <div role="alert" className="rounded-md border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <p>{dashboard.error.message}</p>
          <Button variant="secondary" className="mt-3" onClick={() => dashboard.refetch()}>
            Tentar novamente
          </Button>
        </div>
      </div>
    );
  }

  if (!data) {
    return (
      <div className="space-y-6" aria-busy="true">
        <h1 className="text-2xl font-semibold">Painel</h1>
        <p role="status" className="sr-only">Carregando painel…</p>
        <div className="grid grid-cols-1 gap-3 min-[480px]:grid-cols-2 lg:grid-cols-5">
          {Array.from({ length: 5 }, (_, i) => (
            <div key={i} className="h-24 animate-pulse rounded-lg bg-slate-200" />
          ))}
        </div>
        <div className="h-72 animate-pulse rounded-lg bg-slate-200" />
      </div>
    );
  }

  if (data.summary.invoiceCount === 0 && !hasFilters) {
    return (
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">Painel</h1>
        <EmptyState />
      </div>
    );
  }

  const empty = data.summary.invoiceCount === 0;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold">Painel</h1>
        <a href={exportHref} className={buttonClasses("secondary")}>
          Exportar Excel
        </a>
      </div>

      {options.isError && (
        <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800">
          <p>Não foi possível carregar as opções de filtro (fornecedores e UFs). Os demais filtros e o painel continuam disponíveis.</p>
          <Button variant="secondary" onClick={() => options.refetch()} disabled={options.isFetching}>
            Tentar novamente
          </Button>
        </div>
      )}

      <FilterBar options={options.data} />

      <div aria-busy={dashboard.isFetching} className={dashboard.isFetching ? "opacity-70 transition-opacity" : "transition-opacity"}>
        {empty ? (
          <Card className="py-10 text-center">
            <p className="font-medium">Nenhuma nota encontrada para os filtros atuais.</p>
            <p className="mt-1 text-sm text-slate-600">Ajuste o período, o fornecedor ou a UF, ou limpe os filtros.</p>
          </Card>
        ) : (
          <div className="space-y-6">
            <KpiCards summary={data.summary} />

            <Section title="Total comprado por mês">
              <MonthlyChart data={data.monthly} />
            </Section>

            <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
              <Section title="Maiores fornecedores">
                <RankingList
                  label="Maiores fornecedores"
                  items={data.topSuppliers.map((s) => ({
                    key: s.document,
                    label: s.name,
                    detail: `${formatDocument(s.document)} · ${s.uf} · ${s.invoiceCount} ${s.invoiceCount === 1 ? "nota" : "notas"}`,
                    totalCents: s.totalCents,
                  }))}
                />
              </Section>
              <Section title="Maiores gastos">
                <Tabs
                  label="Agrupar gastos por"
                  tabs={[
                    {
                      id: "produto",
                      label: "Produto",
                      panel: (
                        <RankingList
                          label="Maiores gastos por produto"
                          items={data.topProducts.map((p) => ({
                            key: `${p.description}|${p.ncm}`,
                            label: p.description,
                            detail: `NCM ${p.ncm} · ${p.itemCount} ${p.itemCount === 1 ? "item" : "itens"}`,
                            totalCents: p.totalCents,
                          }))}
                        />
                      ),
                    },
                    {
                      id: "ncm",
                      label: "NCM",
                      panel: (
                        <RankingList
                          label="Maiores gastos por NCM"
                          items={data.topNcm.map((n) => ({
                            key: n.ncm,
                            label: `NCM ${n.ncm}`,
                            detail: `${n.sampleDescription} · ${n.itemCount} ${n.itemCount === 1 ? "item" : "itens"}`,
                            totalCents: n.totalCents,
                          }))}
                        />
                      ),
                    },
                  ]}
                />
              </Section>
            </div>

            <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
              <Section title="Composição dos impostos">
                <TaxBreakdown taxes={data.summary.taxes} taxCents={data.summary.taxCents} />
              </Section>
              <Section title="Valor por CFOP">
                <CfopChart cfops={data.cfops} />
              </Section>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
