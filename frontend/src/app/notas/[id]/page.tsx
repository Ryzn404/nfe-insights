import { Suspense } from "react";
import { InvoiceDetailScreen } from "./InvoiceDetailScreen";

export const metadata = { title: "Nota fiscal | NF-e Insights" };

export default function InvoiceDetailPage() {
  return (
    <Suspense fallback={<p className="text-slate-600">Carregando…</p>}>
      <InvoiceDetailScreen />
    </Suspense>
  );
}
