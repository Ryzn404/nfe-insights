"use client";

import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import { useSearchParams } from "next/navigation";
import { useEffect } from "react";
import { CfopChart } from "@/components/dashboard/CfopChart";
import { EmptyState } from "@/components/dashboard/EmptyState";
import { FilterBar } from "@/components/dashboard/FilterBar";
import { KpiCards } from "@/components/dashboard/KpiCards";
import { MonthlyChart } from "@/components/dashboard/MonthlyChart";
import { RankingList } from "@/components/dashboard/RankingList";
import { TaxBreakdown } from "@/components/dashboard/TaxBreakdown";
import { RUNNING_IMPORT_REFRESH, RunningImportNotice } from "@/components/import/RunningImportNotice";
import { Button } from "@/components/ui/Button";
import { Card } from "@/components/ui/Card";
import { ErrorAlert } from "@/components/ui/ErrorAlert";
import { Tabs } from "@/components/ui/Tabs";
import { apiGet, downloadFile } from "@/lib/api";
import { DASHBOARD_FILTERS, filtersFromSearchParams } from "@/lib/filters";
import { formatCount, formatDocument } from "@/lib/format";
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
  const filters = filtersFromSearchParams(new URLSearchParams(params.toString()), DASHBOARD_FILTERS);
  const hasFilters = Object.keys(filters).length > 0;

  const dashboard = useQuery({
    queryKey: ["dashboard", filters],
    queryFn: () => apiGet<DashboardResponse>("/api/dashboard", filters),
    placeholderData: keepPreviousData,
    staleTime: 0,
    refetchInterval: (q) => (q.state.data?.runningImportId ? RUNNING_IMPORT_REFRESH : false),
  });
  const runningImport = dashboard.data?.runningImportId ?? null;
  const options = useQuery({
    // Quando a importação acaba a chave muda, e os fornecedores e as UFs que ela trouxe entram nos filtros.
    queryKey: ["filters", runningImport],
    queryFn: () => apiGet<FilterOptions>("/api/filters"),
    placeholderData: keepPreviousData,
    staleTime: 0,
  });

  const excel = useMutation({ mutationFn: () => downloadFile("/api/export.xlsx", filters) });
  // Ao navegar, o Next esconde esta tela e guarda o estado: na volta, o erro antigo já não valeria.
  const resetExcel = excel.reset;
  useEffect(() => resetExcel, [resetExcel]);

  const data = dashboard.data;
  // Vale para o banco inteiro, então não pode vir do filtro anterior, que ainda está na tela enquanto a resposta não chega.
  const noInvoices = data?.summary.invoiceCount === 0 && !hasFilters && !dashboard.isPlaceholderData;
  const reload = () => {
    dashboard.refetch();
    if (options.isError) options.refetch();
  };

  if (dashboard.isError && (!data || noInvoices)) {
    return (
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">Painel</h1>
        <FilterBar options={options.data} />
        <ErrorAlert onRetry={reload}>{dashboard.error.message}</ErrorAlert>
      </div>
    );
  }

  if (!data || (noInvoices && dashboard.isFetching && !runningImport)) {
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

  if (noInvoices) {
    return (
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">Painel</h1>
        {runningImport ? <RunningImportNotice id={runningImport} /> : <EmptyState />}
      </div>
    );
  }

  const empty = data.summary.invoiceCount === 0;
  // Durante uma importação a tela se atualiza sozinha: piscar a cada vez atrapalharia a leitura.
  const updating = dashboard.isFetching && (!runningImport || dashboard.isPlaceholderData);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold">Painel</h1>
        <Button variant="secondary" onClick={() => excel.mutate()} disabled={excel.isPending}>
          {excel.isPending ? "Gerando Excel…" : "Exportar Excel"}
        </Button>
      </div>

      {excel.isError && <ErrorAlert>Não foi possível exportar o Excel. {excel.error.message}</ErrorAlert>}
      {dashboard.isError ? (
        <ErrorAlert onRetry={reload} retrying={dashboard.isFetching}>
          Os números abaixo são da última consulta. {dashboard.error.message}
        </ErrorAlert>
      ) : (
        options.isError && (
          <ErrorAlert onRetry={() => options.refetch()} retrying={options.isFetching}>
            Não foi possível carregar as opções de filtro (fornecedores e UFs). Os demais filtros e o painel continuam disponíveis.
          </ErrorAlert>
        )
      )}

      {runningImport && <RunningImportNotice id={runningImport} />}

      <FilterBar options={options.data} />

      {/* Abaixo de 85%, os textos perdem o contraste mínimo, e um servidor lento pode demorar a responder. */}
      <div aria-busy={updating} className={updating ? "opacity-85 transition-opacity" : "transition-opacity"}>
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
                    detail: `${formatDocument(s.document)} · ${s.uf} · ${formatCount(s.invoiceCount)} ${s.invoiceCount === 1 ? "nota" : "notas"}`,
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
                            detail: `NCM ${p.ncm} · ${formatCount(p.itemCount)} ${p.itemCount === 1 ? "item" : "itens"}`,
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
                            detail: `${n.sampleDescription} · ${formatCount(n.itemCount)} ${n.itemCount === 1 ? "item" : "itens"}`,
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
