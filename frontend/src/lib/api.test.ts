import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError, apiDelete, apiGet, apiPost, apiUrl, downloadFile } from "./api";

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

describe("resposta cortada no meio", () => {
  const cut = () =>
    new Response(new ReadableStream({
      start(controller) {
        controller.enqueue(new TextEncoder().encode('{"summary":'));
        controller.error(new TypeError("network error"));
      },
    }));

  it.each([
    ["consulta", () => apiGet("/api/x")],
    ["envio", () => apiPost("/api/x")],
    ["arquivo", () => downloadFile("/api/export.xlsx")],
  ])("%s: avisa em português que a conexão caiu", async (_, call) => {
    stubFetch(cut());
    await expect(call()).rejects.toThrow("Não foi possível conectar ao servidor");
  });
});

describe("downloadFile", () => {
  function stubBrowser() {
    vi.stubGlobal("URL", Object.assign(URL, { createObjectURL: vi.fn(() => "blob:teste"), revokeObjectURL: vi.fn() }));
    const names: string[] = [];
    const click = vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function (this: HTMLAnchorElement) {
      names.push(this.download);
    });
    return { names, restore: () => click.mockRestore() };
  }

  it("salva com o nome que o servidor mandou", async () => {
    const { names, restore } = stubBrowser();
    stubFetch(new Response("conteudo", { headers: { "Content-Disposition": 'attachment; filename="nfe-insights-2026-12-22.xlsx"' } }));
    await downloadFile("/api/export.xlsx", { uf: "SP" });
    expect(fetch).toHaveBeenCalledWith("http://localhost:8080/api/export.xlsx?uf=SP", undefined);
    expect(names).toEqual(["nfe-insights-2026-12-22.xlsx"]);
    restore();
  });

  it("não invalida o arquivo antes de o navegador começar a salvar", async () => {
    vi.useFakeTimers();
    const { restore } = stubBrowser();
    stubFetch(new Response("conteudo"));
    await downloadFile("/api/export.xlsx");
    expect(URL.revokeObjectURL).not.toHaveBeenCalled();
    vi.runAllTimers();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:teste");
    vi.useRealTimers();
    restore();
  });

  it("com o servidor fora do ar, avisa em vez de sair da página ou salvar um erro", async () => {
    const { names, restore } = stubBrowser();
    stubFetch(new TypeError("Failed to fetch"));
    await expect(downloadFile("/api/export.xlsx")).rejects.toThrow("Não foi possível conectar ao servidor");
    expect(names).toEqual([]);
    restore();
  });
});
