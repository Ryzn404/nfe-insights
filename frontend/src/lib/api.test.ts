import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError, apiDelete, apiGet, apiUrl } from "./api";

afterEach(() => vi.unstubAllGlobals());

function stubFetch(res: Response | Error) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async () => {
      if (res instanceof Error) throw res;
      return res;
    }),
  );
}

describe("apiUrl", () => {
  it("monta URL com parâmetros e ignora vazios", () => {
    const url = apiUrl("/api/x", { a: "1", b: undefined, c: "" });
    expect(url).toBe("http://localhost:8080/api/x?a=1");
  });
});

describe("ApiError", () => {
  it("lê detail do Problem Details", async () => {
    stubFetch(
      new Response(JSON.stringify({ title: "Bad", status: 400, detail: "Arquivos demais" }), {
        status: 400,
        headers: { "Content-Type": "application/problem+json" },
      }),
    );
    const err = await failure();
    expect(err).toBeInstanceOf(ApiError);
    expect(err.status).toBe(400);
    expect(err.message).toBe("Arquivos demais");
  });
  it("usa mensagem genérica quando o corpo não é JSON", async () => {
    stubFetch(new Response("boom", { status: 500 }));
    const err = await failure();
    expect(err.status).toBe(500);
    expect(err.message).toMatch(/erro/i);
  });
  it("trata falha de rede", async () => {
    stubFetch(new TypeError("failed"));
    const err = await failure();
    expect(err).toBeInstanceOf(ApiError);
    expect(err.status).toBe(0);
    expect(err.message).toMatch(/conectar/i);
  });
  it("apiDelete aceita 204", async () => {
    stubFetch(new Response(null, { status: 204 }));
    await expect(apiDelete("/api/invoices")).resolves.toBeUndefined();
  });
});

async function failure(): Promise<ApiError> {
  try {
    await apiGet("/api/x");
  } catch (e) {
    return e as ApiError;
  }
  throw new Error("esperava falha");
}
