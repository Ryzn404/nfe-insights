import { ScrollableTable } from "@/components/ui/ScrollableTable";
import { formatCents, formatDecimal } from "@/lib/format";
import type { InvoiceItem } from "@/lib/types";

export function InvoiceItemsTable({ items }: { items: InvoiceItem[] }) {
  return (
    <ScrollableTable label="Itens da nota">
      <table className="w-full min-w-[48rem] text-left text-sm">
        <caption className="sr-only">Itens da nota</caption>
        <thead className="border-b border-slate-200 bg-slate-50 text-slate-700">
          <tr>
            <th scope="col" className="px-4 py-3 font-medium">#</th>
            <th scope="col" className="px-4 py-3 font-medium">Produto</th>
            <th scope="col" className="px-4 py-3 font-medium">NCM</th>
            <th scope="col" className="px-4 py-3 font-medium">CFOP</th>
            <th scope="col" className="px-4 py-3 text-right font-medium">Quantidade</th>
            <th scope="col" className="px-4 py-3 text-right font-medium">Valor unitário</th>
            <th scope="col" className="px-4 py-3 text-right font-medium">Total</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {items.map((item, index) => (
            <tr key={index}>
              <td className="px-4 py-3 tabular">{item.itemNumber}</td>
              <td className="px-4 py-3">
                <span className="block font-medium text-slate-900">{item.description}</span>
                <span className="block text-xs text-slate-600">Código {item.productCode}</span>
              </td>
              <td className="px-4 py-3 tabular">{item.ncm}</td>
              <td className="px-4 py-3 tabular">{item.cfop}</td>
              <td className="whitespace-nowrap px-4 py-3 text-right tabular">{`${formatDecimal(item.quantity)} ${item.unit}`}</td>
              <td className="whitespace-nowrap px-4 py-3 text-right tabular">{`R$ ${formatDecimal(item.unitPrice, 2)}`}</td>
              <td className="whitespace-nowrap px-4 py-3 text-right font-medium tabular">{formatCents(item.totalCents)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </ScrollableTable>
  );
}
