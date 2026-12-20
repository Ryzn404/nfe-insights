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

export async function apiGet<T>(path: string, params?: Record<string, string | number | undefined | null>): Promise<T> {
  const res = await request(path, { headers: { Accept: "application/json" } }, params);
  return (await res.json()) as T;
}

export async function apiPost<T>(path: string, body?: unknown): Promise<T> {
  const res = await request(path, {
    method: "POST",
    headers: { Accept: "application/json", ...(body !== undefined ? { "Content-Type": "application/json" } : {}) },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  return (await res.json()) as T;
}

export async function apiDelete(path: string): Promise<void> {
  await request(path, { method: "DELETE" });
}
