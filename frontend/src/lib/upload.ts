import { ApiError, GENERIC_ERROR, NETWORK_ERROR, apiUrl, errorFromBody } from "./api";
import { formatCount } from "./format";
import type { ImportJob } from "./types";

export const MAX_FILES = 2000;
export const MAX_BYTES = 50 * 1024 * 1024;

export type Validation = { ok: true } | { ok: false; message: string };

export function validateSelection(files: File[]): Validation {
  if (files.length === 0) return { ok: false, message: "Selecione ao menos um arquivo .xml ou .zip." };
  const invalid = files.filter((f) => !/\.(xml|zip)$/i.test(f.name));
  if (invalid.length > 0) {
    const names = invalid.slice(0, 3).map((f) => f.name).join(", ");
    const more = invalid.length > 3 ? ` e mais ${invalid.length - 3}` : "";
    return { ok: false, message: `Apenas arquivos .xml ou .zip são aceitos. Remova: ${names}${more}.` };
  }
  if (files.length > MAX_FILES) {
    return { ok: false, message: `Selecione no máximo 2.000 arquivos por importação (você escolheu ${formatCount(files.length)}).` };
  }
  const total = files.reduce((sum, f) => sum + f.size, 0);
  if (total > MAX_BYTES) {
    return { ok: false, message: "O tamanho total dos arquivos excede 50 MB. Divida em mais de uma importação." };
  }
  return { ok: true };
}

export function uploadFiles(files: File[], onProgress: (percent: number) => void): Promise<ImportJob> {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open("POST", apiUrl("/api/imports"));
    xhr.setRequestHeader("Accept", "application/json");
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable && e.total > 0) onProgress(Math.min(100, Math.round((e.loaded / e.total) * 100)));
    };
    xhr.onload = () => {
      if (xhr.status >= 200 && xhr.status < 300) {
        try {
          onProgress(100);
          resolve(JSON.parse(xhr.responseText) as ImportJob);
        } catch {
          reject(new ApiError(xhr.status, GENERIC_ERROR));
        }
      } else {
        reject(errorFromBody(xhr.status, xhr.responseText));
      }
    };
    xhr.onerror = () => reject(new ApiError(0, NETWORK_ERROR));
    xhr.ontimeout = () => reject(new ApiError(0, NETWORK_ERROR));
    const form = new FormData();
    for (const f of files) form.append("files", f, f.name);
    xhr.send(form);
  });
}
