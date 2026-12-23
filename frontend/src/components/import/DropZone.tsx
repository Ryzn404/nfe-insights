"use client";

import { useEffect, useRef, useState, type DragEvent } from "react";

type Props = {
  onFiles: (files: File[]) => void;
  disabled?: boolean;
  error?: string | null;
};

export function DropZone({ onFiles, disabled = false, error }: Props) {
  const inputRef = useRef<HTMLInputElement>(null);
  const [dragging, setDragging] = useState(false);

  // Solto fora da área, o navegador abriria o arquivo no lugar do app.
  useEffect(() => {
    function block(e: globalThis.DragEvent) {
      if (e.defaultPrevented || !e.dataTransfer?.types.includes("Files")) return;
      e.preventDefault();
      e.dataTransfer.dropEffect = "none";
    }
    window.addEventListener("dragover", block);
    window.addEventListener("drop", block);
    return () => {
      window.removeEventListener("dragover", block);
      window.removeEventListener("drop", block);
    };
  }, []);

  function handleDrop(e: DragEvent<HTMLDivElement>) {
    e.preventDefault();
    setDragging(false);
    if (disabled) return;
    const files = Array.from(e.dataTransfer.files);
    if (files.length > 0) onFiles(files);
  }

  return (
    <div>
      <div
        role="button"
        tabIndex={disabled ? -1 : 0}
        aria-disabled={disabled}
        aria-describedby="dropzone-help dropzone-error"
        onClick={() => !disabled && inputRef.current?.click()}
        onKeyDown={(e) => {
          if (!disabled && (e.key === "Enter" || e.key === " ")) {
            e.preventDefault();
            inputRef.current?.click();
          }
        }}
        onDragOver={(e) => {
          e.preventDefault();
          if (!disabled) setDragging(true);
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={handleDrop}
        className={`flex cursor-pointer flex-col items-center justify-center gap-1 rounded-lg border-2 border-dashed px-6 py-10 text-center transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700 focus-visible:ring-offset-2 ${
          dragging ? "border-teal-700 bg-teal-50" : "border-slate-300 bg-white hover:bg-slate-50"
        } ${disabled ? "cursor-not-allowed opacity-60" : ""}`}
      >
        <span className="text-base font-medium text-slate-900">Arraste arquivos aqui ou clique para escolher</span>
        <span id="dropzone-help" className="text-sm text-slate-600">
          Arquivos .xml de NF-e ou .zip com várias notas. Até 2.000 arquivos ou 50 MB por importação.
        </span>
        <input
          ref={inputRef}
          type="file"
          accept=".xml,.zip"
          multiple
          tabIndex={-1}
          aria-label="Escolher arquivos XML ou ZIP"
          className="hidden"
          disabled={disabled}
          onChange={(e) => {
            const files = Array.from(e.target.files ?? []);
            e.target.value = "";
            if (files.length > 0) onFiles(files);
          }}
        />
      </div>
      <p id="dropzone-error" role="alert" className={error ? "mt-2 text-sm font-medium text-red-700" : "sr-only"}>
        {error ?? ""}
      </p>
    </div>
  );
}
