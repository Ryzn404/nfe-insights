import { Suspense } from "react";
import { InvoiceListScreen } from "./InvoiceListScreen";

export const metadata = { title: "Notas | NF-e Insights" };

export default function InvoicesPage() {
  return (
    <Suspense fallback={<p className="text-slate-600">Carregando…</p>}>
      <InvoiceListScreen />
    </Suspense>
  );
}
