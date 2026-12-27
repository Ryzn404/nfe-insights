"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { useParams, useSearchParams } from "next/navigation";
import { InvoiceItemsTable } from "@/components/invoices/InvoiceItemsTable";
import { Button } from "@/components/ui/Button";
import { Card } from "@/components/ui/Card";
import { ApiError, apiGet } from "@/lib/api";
import { formatAccessKey, formatCents, formatDocument, formatIsoDate } from "@/lib/format";
import type { InvoiceDetail } from "@/lib/types";

/** A lista passa a busca e a página dela no endereço da nota. */
function BackLink() {
  const query = useSearchParams().toString();
  return (
    <Link
      href={query ? `/notas?${query}` : "/notas"}
      className="inline-block rounded text-sm font-medium text-teal-800 underline underline-offset-2 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700"
    >
      ← Voltar para as notas
    </Link>
  );
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div>
      <dt className="text-sm text-slate-600">{label}</dt>
      <dd className="mt-0.5 text-sm font-medium text-slate-900">{children}</dd>
    </div>
  );
}

/** Sem nota para mostrar, a tela ainda precisa de título: é por ele que o leitor de tela diz onde a pessoa está. */
function WithoutInvoice({ children, busy }: { children: React.ReactNode; busy?: boolean }) {
  return (
    <div className="space-y-4" aria-busy={busy}>
      <BackLink />
      <h1 className="text-2xl font-semibold">Nota fiscal</h1>
      {children}
    </div>
  );
}

export function InvoiceDetailScreen() {
  const { id } = useParams<{ id: string }>();
  const valid = /^\d+$/.test(id);
  const query = useQuery({
    queryKey: ["invoice", id],
    queryFn: () => apiGet<InvoiceDetail>(`/api/invoices/${id}`),
    enabled: valid,
    retry: (count, error) => !(error instanceof ApiError && error.status === 404) && count < 1,
  });

  if (!valid || (query.error instanceof ApiError && query.error.status === 404)) {
    return (
      <WithoutInvoice>
        <p role="alert" className="rounded-md border border-slate-200 bg-white p-4 text-sm">Nota não encontrada.</p>
      </WithoutInvoice>
    );
  }
  if (query.isError) {
    return (
      <WithoutInvoice>
        <div role="alert" className="rounded-md border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <p>{query.error.message}</p>
          <Button variant="secondary" className="mt-3" onClick={() => query.refetch()}>
            Tentar novamente
          </Button>
        </div>
      </WithoutInvoice>
    );
  }
  const inv = query.data;
  if (!inv) {
    return (
      <WithoutInvoice busy>
        <p role="status" className="sr-only">Carregando nota…</p>
        <div className="h-48 animate-pulse rounded-lg bg-slate-200" />
        <div className="h-48 animate-pulse rounded-lg bg-slate-200" />
      </WithoutInvoice>
    );
  }

  // Quem é do exterior tem outra identificação, que pode ter o formato de um CNPJ, como o VAT holandês.
  const abroad = inv.recipientUf === "EX";
  const recipientDocument = abroad ? inv.recipientDocument : formatDocument(inv.recipientDocument ?? "");

  const taxes = [
    ["ICMS", inv.taxes.icmsCents],
    ["ICMS-ST", inv.taxes.icmsStCents],
    ["IPI", inv.taxes.ipiCents],
    ["PIS", inv.taxes.pisCents],
    ["COFINS", inv.taxes.cofinsCents],
    ["Tributos aproximados", inv.taxes.approximateTaxesCents],
  ] as const;

  return (
    <div className="space-y-6">
      <BackLink />
      <div>
        <h1 className="text-2xl font-semibold">
          Nota {inv.number} <span className="font-normal text-slate-600">· série {inv.series}</span>
        </h1>
        <p className="mt-1 break-all text-sm text-slate-600">
          Chave de acesso: <span className="tabular">{formatAccessKey(inv.accessKey)}</span>
        </p>
      </div>

      <Card>
        <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <Field label="Emissão">{formatIsoDate(inv.issueDate)}</Field>
          <Field label="Emitente">
            {inv.issuerName}
            <span className="block text-xs font-normal tabular text-slate-600">
              {formatDocument(inv.issuerDocument)} · {inv.issuerUf}
            </span>
          </Field>
          <Field label="Destinatário">
            {inv.recipientName ? (
              <>
                {inv.recipientName}
                <span className="block text-xs font-normal tabular text-slate-600">
                  {[recipientDocument, inv.recipientUf].filter(Boolean).join(" · ")}
                </span>
              </>
            ) : recipientDocument ? (
              <span className="tabular">{recipientDocument}</span>
            ) : (
              <span className="font-normal text-slate-600">Não informado</span>
            )}
          </Field>
          <Field label="Valor total">
            <span className="text-lg tabular">{formatCents(inv.totalCents)}</span>
          </Field>
        </dl>
        <h2 className="mt-6 mb-3 text-sm font-semibold text-slate-700">Impostos da nota</h2>
        <dl className="grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-6">
          {taxes.map(([label, cents]) => (
            <Field key={label} label={label}>
              <span className="tabular">{formatCents(cents)}</span>
            </Field>
          ))}
        </dl>
      </Card>

      <section aria-labelledby="itens-titulo" className="space-y-3">
        <h2 id="itens-titulo" className="text-lg font-semibold">
          Itens ({inv.items.length})
        </h2>
        <InvoiceItemsTable items={inv.items} />
      </section>
    </div>
  );
}
