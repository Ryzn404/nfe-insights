import Link from "next/link";
import { formatCents, formatDocument, formatIsoDate } from "@/lib/format";
import type { InvoiceSummary } from "@/lib/types";

/** `query` é a busca atual da lista, levada ao detalhe para o "Voltar" cair no mesmo lugar. */
export function InvoiceTable({ invoices, query = "" }: { invoices: InvoiceSummary[]; query?: string }) {
  if (invoices.length === 0) {
    return <p className="py-8 text-center text-sm text-slate-600">Nenhuma nota encontrada.</p>;
  }
  return (
    <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-sm">
      <table className="w-full min-w-[40rem] text-left text-sm">
        <caption className="sr-only">Notas fiscais</caption>
        <thead className="border-b border-slate-200 bg-slate-50 text-slate-700">
          <tr>
            <th scope="col" className="px-4 py-3 font-medium">Data</th>
            <th scope="col" className="px-4 py-3 font-medium">Número / série</th>
            <th scope="col" className="px-4 py-3 font-medium">Emitente</th>
            <th scope="col" className="px-4 py-3 font-medium">UF</th>
            <th scope="col" className="px-4 py-3 text-right font-medium">Itens</th>
            <th scope="col" className="px-4 py-3 text-right font-medium">Valor</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {invoices.map((inv) => (
            <tr key={inv.id} className="hover:bg-slate-50">
              <td className="whitespace-nowrap px-4 py-3 tabular">{formatIsoDate(inv.issueDate)}</td>
              <td className="whitespace-nowrap px-4 py-3 tabular">
                <Link
                  href={`/notas/${inv.id}${query && `?${query}`}`}
                  aria-label={`Abrir nota ${inv.number}, série ${inv.series}`}
                  className="rounded font-medium text-teal-800 underline underline-offset-2 hover:text-teal-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700"
                >
                  {inv.number} / {inv.series}
                </Link>
              </td>
              <td className="px-4 py-3">
                <span className="block font-medium text-slate-900">{inv.issuerName}</span>
                <span className="block text-xs tabular text-slate-600">{formatDocument(inv.issuerDocument)}</span>
              </td>
              <td className="px-4 py-3">{inv.issuerUf}</td>
              <td className="px-4 py-3 text-right tabular">{inv.itemCount}</td>
              <td className="whitespace-nowrap px-4 py-3 text-right font-medium tabular">{formatCents(inv.totalCents)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
