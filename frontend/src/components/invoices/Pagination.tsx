import { useEffect, useRef } from "react";
import { Button } from "@/components/ui/Button";
import { formatCount } from "@/lib/format";

/** `page` é o índice zero-based, como na API. */
export function Pagination({
  page,
  totalPages,
  totalElements,
  onPageChange,
}: {
  page: number;
  totalPages: number;
  totalElements: number;
  onPageChange: (page: number) => void;
}) {
  const pages = Math.max(totalPages, 1);
  const prevRef = useRef<HTMLButtonElement>(null);
  const nextRef = useRef<HTMLButtonElement>(null);
  const clicked = useRef<"prev" | "next" | null>(null);

  // Se o botão clicado acabou desabilitado (chegou à primeira/última página),
  // o foco passa para o botão oposto em vez de se perder.
  useEffect(() => {
    const was = clicked.current;
    clicked.current = null;
    if (was === "prev" && prevRef.current?.disabled) nextRef.current?.focus();
    if (was === "next" && nextRef.current?.disabled) prevRef.current?.focus();
  }, [page]);
  return (
    <nav aria-label="Paginação" className="flex flex-wrap items-center justify-between gap-3">
      <p className="text-sm text-slate-700" aria-live="polite">
        Página {formatCount(page + 1)} de {formatCount(pages)} · {formatCount(totalElements)}{" "}
        {totalElements === 1 ? "nota" : "notas"}
      </p>
      <div className="flex gap-2">
        <Button
          ref={prevRef}
          variant="secondary"
          disabled={page <= 0}
          onClick={() => {
            clicked.current = "prev";
            onPageChange(page - 1);
          }}
        >
          Anterior
        </Button>
        <Button
          ref={nextRef}
          variant="secondary"
          disabled={page >= pages - 1}
          onClick={() => {
            clicked.current = "next";
            onPageChange(page + 1);
          }}
        >
          Próxima
        </Button>
      </div>
    </nav>
  );
}
