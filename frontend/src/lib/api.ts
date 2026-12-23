export const API_BASE = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

export class ApiError extends Error {
  readonly status: number;
  constructor(status: number, message: string) {
    super(message);
    this.name = "ApiError";
    this.status = status;
  }
}

export const GENERIC_ERROR = "Ocorreu um erro ao processar a solicitação. Tente novamente.";
export const NETWORK_ERROR = "Não foi possível conectar ao servidor. Verifique sua conexão e tente novamente.";

export function apiUrl(path: string, params?: Record<string, string | number | undefined | null>): string {
  const url = new URL(path, API_BASE);
  if (params) {
    for (const [key, value] of Object.entries(params)) {
      if (value !== undefined && value !== null && value !== "") url.searchParams.set(key, String(value));
    }
  }
  return url.toString();
}

/** Extrai `detail` de um Problem Details; cai na mensagem genérica. */
export function errorFromBody(status: number, body: string): ApiError {
  try {
    const parsed = JSON.parse(body) as { detail?: unknown };
    if (parsed && typeof parsed.detail === "string" && parsed.detail) {
      return new ApiError(status, parsed.detail);
    }
  } catch {
    // corpo não é JSON
  }
  return new ApiError(status, GENERIC_ERROR);
}

async function request(path: string, init?: RequestInit, params?: Record<string, string | number | undefined | null>) {
  let res: Response;
  try {
    res = await fetch(apiUrl(path, params), init);
  } catch {
    throw new ApiError(0, NETWORK_ERROR);
  }
  if (!res.ok) throw errorFromBody(res.status, await res.text().catch(() => ""));
  return res;
}

/** A conexão também pode cair com a resposta pela metade. */
async function received<T>(body: Promise<T>): Promise<T> {
  try {
    return await body;
  } catch {
    throw new ApiError(0, NETWORK_ERROR);
  }
}

export async function apiGet<T>(path: string, params?: Record<string, string | number | undefined | null>): Promise<T> {
  const res = await request(path, { headers: { Accept: "application/json" } }, params);
  return received(res.json() as Promise<T>);
}

export async function apiPost<T>(path: string, body?: unknown): Promise<T> {
  const res = await request(path, {
    method: "POST",
    headers: { Accept: "application/json", ...(body !== undefined ? { "Content-Type": "application/json" } : {}) },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  return received(res.json() as Promise<T>);
}

/**
 * Baixa pelo fetch em vez de um link: com o servidor fora do ar, o link tiraria a pessoa do app, e um erro do
 * servidor seria salvo como se fosse a planilha.
 */
export async function downloadFile(path: string, params?: Record<string, string | undefined>): Promise<void> {
  const res = await request(path, undefined, params);
  const name = /filename="?([^";]+)"?/.exec(res.headers.get("Content-Disposition") ?? "")?.[1];
  const url = URL.createObjectURL(await received(res.blob()));
  const link = document.createElement("a");
  link.href = url;
  link.download = name ?? path.slice(path.lastIndexOf("/") + 1);
  link.click();
  // O Safari começa a salvar depois do clique: liberado na hora, o arquivo já não existiria.
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}

export async function apiDelete(path: string): Promise<void> {
  await request(path, { method: "DELETE" });
}
