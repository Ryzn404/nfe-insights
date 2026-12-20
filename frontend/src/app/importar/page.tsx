import { Suspense } from "react";
import { ImportScreen } from "./ImportScreen";

export const metadata = { title: "Importar notas | NF-e Insights" };

export default function ImportPage() {
  return (
    <Suspense fallback={<p className="text-slate-600">Carregando…</p>}>
      <ImportScreen />
    </Suspense>
  );
}
