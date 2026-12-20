import { ProgressBar } from "@/components/ui/ProgressBar";

type Props =
  | { phase: "uploading"; uploadPercent: number }
  | { phase: "processing"; processed: number; total: number };

export function ImportProgress(props: Props) {
  const percent =
    props.phase === "uploading"
      ? props.uploadPercent
      : props.total > 0
        ? (props.processed / props.total) * 100
        : 0;
  const text =
    props.phase === "uploading"
      ? `Enviando arquivos… ${Math.round(props.uploadPercent)}%`
      : `Processando ${props.processed} de ${props.total} arquivos`;
  return (
    <div className="space-y-2">
      <p aria-live="polite" className="text-sm font-medium tabular-nums text-slate-800">
        <span>{text}</span>
      </p>
      <ProgressBar value={percent} label={props.phase === "uploading" ? "Envio dos arquivos" : "Processamento das notas"} />
    </div>
  );
}
