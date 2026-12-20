import { Suspense } from "react";
import { DashboardScreen } from "./DashboardScreen";

export default function Home() {
  return (
    <Suspense fallback={<p className="text-slate-600">Carregando…</p>}>
      <DashboardScreen />
    </Suspense>
  );
}
