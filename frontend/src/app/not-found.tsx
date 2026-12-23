import Link from "next/link";
import { buttonClasses } from "@/components/ui/Button";

export default function NotFound() {
  return (
    <div className="space-y-4">
      <title>Página não encontrada | NF-e Insights</title>
      <h1 className="text-2xl font-semibold">Página não encontrada</h1>
      <p className="text-sm text-slate-700">Confira o endereço ou volte ao painel.</p>
      <Link href="/" className={buttonClasses("secondary")}>
        Ir para o painel
      </Link>
    </div>
  );
}
