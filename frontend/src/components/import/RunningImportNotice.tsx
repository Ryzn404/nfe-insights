import Link from "next/link";

/** Enquanto uma importação roda, o painel e a lista se atualizam neste intervalo, em milissegundos. */
export const RUNNING_IMPORT_REFRESH = 2000;

export function RunningImportNotice({ id }: { id: string }) {
  return (
    <p role="status" className="rounded-md border border-teal-200 bg-teal-50 p-3 text-sm text-teal-900">
      Importação em andamento: esta tela ainda não tem todas as notas e se atualiza sozinha.{" "}
      <Link
        href={`/importar?job=${id}`}
        className="rounded font-medium underline underline-offset-2 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700"
      >
        Ver progresso
      </Link>
    </p>
  );
}
