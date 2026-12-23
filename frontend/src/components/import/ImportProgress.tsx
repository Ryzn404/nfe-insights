import { useState } from "react";
import { ProgressBar } from "@/components/ui/ProgressBar";
import { formatCount } from "@/lib/format";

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
      : `Processando ${formatCount(props.processed)} de ${formatCount(props.total)} arquivos`;
  // A barra atualiza a cada consulta; a região live só muda quando a fase muda
  // ou o progresso cruza um múltiplo de 10 pontos percentuais.
  const bucket = Math.floor(percent / 10);
  const [announced, setAnnounced] = useState({ phase: props.phase, bucket, text });
  let live = announced;
  if (announced.phase !== props.phase || announced.bucket !== bucket) {
    live = { phase: props.phase, bucket, text };
    setAnnounced(live);
  }
  return (
    <div className="space-y-2">
      <p className="text-sm font-medium tabular-nums text-slate-800">
        <span aria-hidden="true">{text}</span>
        <span aria-live="polite" className="sr-only">{live.text}</span>
      </p>
      <ProgressBar value={percent} label={props.phase === "uploading" ? "Envio dos arquivos" : "Processamento das notas"} />
    </div>
  );
}
