import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Activity } from "react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, apiDelete, apiGet, downloadFile } from "@/lib/api";
import type { ImportJob } from "@/lib/types";
import { uploadFiles } from "@/lib/upload";
import { ImportScreen } from "./ImportScreen";

const push = vi.fn();
const replace = vi.fn();
const router = { push, replace };
let search = "";

vi.mock("next/navigation", () => ({
  useRouter: () => router,
  useSearchParams: () => new URLSearchParams(search),
}));
vi.mock("@/lib/api", async (orig) => ({
  ...(await orig<typeof import("@/lib/api")>()),
  apiDelete: vi.fn(() => new Promise(() => {})),
  apiGet: vi.fn(),
  apiPost: vi.fn(() => new Promise(() => {})),
  downloadFile: vi.fn(),
}));
vi.mock("@/lib/upload", async (orig) => ({
  ...(await orig<typeof import("@/lib/upload")>()),
  uploadFiles: vi.fn(),
}));

beforeEach(() => {
  push.mockClear();
  replace.mockClear();
  search = "";
  vi.mocked(apiGet).mockReset().mockResolvedValue({ runningImportId: null });
});

const runningJob = {
  id: "job-7", status: "RUNNING", totalFiles: 1900, processedFiles: 250, importedCount: 250, duplicateCount: 0, invalidCount: 0,
};

function ui() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return (
    <QueryClientProvider client={client}>
      <ImportScreen />
    </QueryClientProvider>
  );
}

describe("ImportScreen: confirmação de apagar", () => {
  it("ao abrir, o foco vai para Cancelar", async () => {
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Apagar todos os dados" }));
    expect(screen.getByRole("alertdialog")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Cancelar" })).toHaveFocus();
  });

  it("Esc cancela", async () => {
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Apagar todos os dados" }));
    await userEvent.keyboard("{Escape}");
    expect(screen.queryByRole("alertdialog")).toBeNull();
  });

  it("ao fechar, o foco volta para Apagar todos os dados", async () => {
    render(ui());
    const trigger = screen.getByRole("button", { name: "Apagar todos os dados" });
    await userEvent.click(trigger);
    await userEvent.click(screen.getByRole("button", { name: "Cancelar" }));
    expect(trigger).toHaveFocus();
    await userEvent.click(trigger);
    await userEvent.keyboard("{Escape}");
    expect(trigger).toHaveFocus();
  });
});

describe("ImportScreen: envio e acompanhamento", () => {
  it("não fica consultando uma importação que não existe", async () => {
    search = "job=00000000-0000-0000-0000-000000000000";
    vi.mocked(apiGet).mockRejectedValue(new ApiError(404, "Importação não encontrada."));
    render(ui());
    expect(await screen.findByText("Importação não encontrada.")).toBeInTheDocument();
    await act(() => new Promise((done) => setTimeout(done, 1200)));
    expect(apiGet).toHaveBeenCalledTimes(1);
  });

  it("um endereço editado à mão não consulta outra parte da API", async () => {
    search = "job=../invoices";
    vi.mocked(apiGet).mockClear().mockResolvedValue({ content: [] });
    render(ui());
    expect(await screen.findByText("Importação não encontrada.")).toBeInTheDocument();
    expect(apiGet).not.toHaveBeenCalled();
    expect(screen.getByRole("button", { name: "Carregar dados de exemplo" })).toBeEnabled();
  });

  it("outra ação tira da tela o aviso do arquivo recusado", async () => {
    render(ui());
    const input = document.querySelector("input[type=file]") as HTMLInputElement;
    fireEvent.change(input, { target: { files: [new File(["x"], "contrato.pdf")] } });
    expect(screen.getByText(/Remova: contrato.pdf/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Carregar dados de exemplo" }));
    expect(screen.queryByText(/Remova: contrato.pdf/)).toBeNull();
  });

  it("se o relatório não carrega, dá para tentar de novo", async () => {
    search = "job=job-1";
    let attempts = 0;
    vi.mocked(apiGet).mockReset().mockImplementation(async (path: string) => {
      if (!path.endsWith("/files")) return { id: "job-1", status: "COMPLETED", importedCount: 0, duplicateCount: 0, invalidCount: 1 };
      if (++attempts === 1) throw new ApiError(0, "Sem conexão");
      return [{ index: 0, fileName: "ruim.xml", outcome: "INVALID", message: "XML malformado", accessKey: null, invoiceId: null }];
    });
    render(ui());
    expect(screen.getByRole("status")).toHaveTextContent("Carregando o relatório…");
    expect(await screen.findByText(/Não foi possível carregar o relatório de arquivos/)).toBeInTheDocument();
    expect(screen.queryByText("Carregando o relatório…")).toBeNull();
    await userEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(await screen.findByText("ruim.xml")).toBeInTheDocument();
  });

  it("se a importação foi apagada em outra aba, a tela não fica presa em Processando", async () => {
    search = "job=job-7";
    let deleted = false;
    vi.mocked(apiGet).mockImplementation(async () => {
      if (deleted) throw new ApiError(404, "Importação não encontrada.");
      return runningJob;
    });
    render(ui());
    expect(await screen.findByRole("progressbar")).toBeInTheDocument();
    deleted = true;
    expect(await screen.findByText("Importação não encontrada.")).toBeInTheDocument();
    expect(screen.queryByRole("progressbar")).toBeNull();
    expect(screen.getByRole("button", { name: "Carregar dados de exemplo" })).toBeEnabled();
  });

  it("aberta em outra aba, mostra a importação que está rodando", async () => {
    vi.mocked(apiGet).mockImplementation(async (path: string) => {
      if (path !== "/api/invoices") throw new Error(path);
      return { runningImportId: "job-7" };
    });
    render(ui());
    await waitFor(() => expect(replace).toHaveBeenCalledExactlyOnceWith("/importar?job=job-7"));
  });

  it("com o servidor demorando a responder, diz o que está fazendo", async () => {
    vi.mocked(uploadFiles).mockReturnValue(new Promise(() => {}));
    vi.mocked(downloadFile).mockReturnValue(new Promise(() => {}));
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Baixar ZIP de demonstração" }));
    expect(screen.getByRole("button", { name: "Baixando ZIP de demonstração…" })).toBeDisabled();
    await userEvent.upload(screen.getByLabelText("Escolher arquivos XML ou ZIP"), new File(["<NFe/>"], "a.xml"));
    expect(screen.getByRole("progressbar", { name: "Envio dos arquivos" })).toHaveAttribute("aria-valuenow", "0");
  });

  it("com o servidor demorando a criar o exemplo, o botão avisa", async () => {
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Carregar dados de exemplo" }));
    expect(screen.getByRole("button", { name: "Carregando dados de exemplo…" })).toBeDisabled();
  });

  it("quem saiu da tela durante o envio não é puxado de volta", async () => {
    let finish: (job: ImportJob) => void = () => {};
    vi.mocked(uploadFiles).mockReturnValue(new Promise((resolve) => { finish = resolve; }));
    const { unmount } = render(ui());
    await userEvent.upload(screen.getByLabelText("Escolher arquivos XML ou ZIP"), new File(["<NFe/>"], "a.xml"));
    expect(uploadFiles).toHaveBeenCalled();
    unmount();
    finish({ id: "abc" } as ImportJob);
    await new Promise((done) => setTimeout(done, 20));
    expect(push).not.toHaveBeenCalled();
  });

  it("soltar um arquivo fora da área não faz o navegador sair do app", () => {
    render(ui());
    for (const type of ["dragover", "drop"]) {
      const event = Object.assign(new Event(type, { bubbles: true, cancelable: true }), {
        dataTransfer: { types: ["Files"], files: [], dropEffect: "copy" },
      });
      document.body.dispatchEvent(event);
      expect(event.defaultPrevented).toBe(true);
    }
  });

  it("avisa na página quando o ZIP de demonstração não baixa", async () => {
    vi.mocked(downloadFile).mockRejectedValue(new ApiError(0, "Servidor fora do ar"));
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Baixar ZIP de demonstração" }));
    expect(downloadFile).toHaveBeenCalledWith("/api/samples/demo.zip");
    expect(await screen.findByText("Servidor fora do ar")).toBeInTheDocument();
  });
});

/** O Next guarda a tela anterior escondida num Activity, com o estado dela. */
describe("ImportScreen: ao sair e voltar", () => {
  const client = new QueryClient();
  const screenIn = (mode: "visible" | "hidden") => (
    <QueryClientProvider client={client}>
      <Activity mode={mode}>
        <ImportScreen />
      </Activity>
    </QueryClientProvider>
  );

  it("não repete o aviso de que tudo foi apagado", async () => {
    vi.mocked(apiDelete).mockResolvedValueOnce();
    const { rerender } = render(screenIn("visible"));
    await userEvent.click(screen.getByRole("button", { name: "Apagar todos os dados" }));
    await userEvent.click(screen.getByRole("button", { name: "Sim, apagar tudo" }));
    expect(await screen.findByText("Todos os dados foram apagados.")).toBeInTheDocument();
    rerender(screenIn("hidden"));
    rerender(screenIn("visible"));
    expect(screen.queryByText("Todos os dados foram apagados.")).toBeNull();
  });

  it("não deixa a confirmação de apagar aberta nem um erro antigo", async () => {
    vi.mocked(downloadFile).mockRejectedValue(new ApiError(0, "Servidor fora do ar"));
    const { rerender } = render(screenIn("visible"));
    await userEvent.click(screen.getByRole("button", { name: "Baixar ZIP de demonstração" }));
    expect(await screen.findByText("Servidor fora do ar")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Apagar todos os dados" }));
    rerender(screenIn("hidden"));
    rerender(screenIn("visible"));
    expect(screen.queryByRole("alertdialog")).toBeNull();
    expect(screen.queryByText("Servidor fora do ar")).toBeNull();
  });

  it("quem saiu enquanto os dados eram apagados não é puxado de volta", async () => {
    let finish = () => {};
    vi.mocked(apiDelete).mockReturnValueOnce(new Promise((resolve) => { finish = resolve; }));
    const { rerender } = render(screenIn("visible"));
    await userEvent.click(screen.getByRole("button", { name: "Apagar todos os dados" }));
    await userEvent.click(screen.getByRole("button", { name: "Sim, apagar tudo" }));
    rerender(screenIn("hidden"));
    await act(async () => {
      finish();
      await new Promise((done) => setTimeout(done, 20));
    });
    expect(replace).not.toHaveBeenCalled();
  });

  it("o relatório de um envio que terminou depois da saída abre na volta", async () => {
    let finish = () => {};
    vi.mocked(uploadFiles).mockReturnValueOnce(new Promise((resolve) => { finish = () => resolve({ id: "job-9" } as ImportJob); }));
    const { rerender, container } = render(screenIn("visible"));
    fireEvent.change(container.querySelector('input[type="file"]')!, { target: { files: [new File(["<nfe/>"], "nota.xml")] } });
    rerender(screenIn("hidden"));
    await act(async () => {
      finish();
      await new Promise((done) => setTimeout(done, 20));
    });
    expect(push).not.toHaveBeenCalled();
    expect(replace).not.toHaveBeenCalled();
    rerender(screenIn("visible"));
    expect(replace).toHaveBeenCalledExactlyOnceWith("/importar?job=job-9");
  });

  /** O Link cancela o clique e troca de tela só quando a outra fica pronta: até lá, esta continua visível. */
  const withMenu = (mode: "visible" | "hidden") => (
    <>
      <a href="/outra" onClick={(e) => e.preventDefault()}>Outra tela</a>
      <a href={window.location.pathname} onClick={(e) => e.preventDefault()}>Importar</a>
      {screenIn(mode)}
    </>
  );
  const settle = () => act(() => new Promise((done) => setTimeout(done, 20)));

  it("quem clica em outra tela no instante em que o envio termina vai para ela", async () => {
    let finish = () => {};
    vi.mocked(uploadFiles).mockReturnValueOnce(new Promise((resolve) => { finish = () => resolve({ id: "job-9" } as ImportJob); }));
    const { rerender, container } = render(withMenu("visible"));
    fireEvent.change(container.querySelector('input[type="file"]')!, { target: { files: [new File(["<nfe/>"], "nota.xml")] } });
    await userEvent.click(screen.getByRole("link", { name: "Outra tela" }));
    finish();
    await settle();
    expect(push).not.toHaveBeenCalled();
    rerender(withMenu("hidden"));
    rerender(withMenu("visible"));
    expect(push).not.toHaveBeenCalled();
    expect(replace).toHaveBeenCalledExactlyOnceWith("/importar?job=job-9");
  });

  it("quem desiste de sair antes de a outra tela abrir vê o progresso", async () => {
    let finish = () => {};
    vi.mocked(uploadFiles).mockReturnValueOnce(new Promise((resolve) => { finish = () => resolve({ id: "job-9" } as ImportJob); }));
    const { container } = render(withMenu("visible"));
    fireEvent.change(container.querySelector('input[type="file"]')!, { target: { files: [new File(["<nfe/>"], "nota.xml")] } });
    await userEvent.click(screen.getByRole("link", { name: "Outra tela" }));
    finish();
    await settle();
    await userEvent.click(screen.getByRole("link", { name: "Importar" }));
    expect(push).toHaveBeenCalledExactlyOnceWith("/importar?job=job-9");
  });

  it("quem clica em outra tela enquanto os dados são apagados vai para ela", async () => {
    let finish = () => {};
    vi.mocked(apiDelete).mockReturnValueOnce(new Promise((resolve) => { finish = resolve; }));
    render(withMenu("visible"));
    await userEvent.click(screen.getByRole("button", { name: "Apagar todos os dados" }));
    await userEvent.click(screen.getByRole("button", { name: "Sim, apagar tudo" }));
    await userEvent.click(screen.getByRole("link", { name: "Outra tela" }));
    finish();
    await settle();
    expect(replace).not.toHaveBeenCalled();
  });

  it("quem clica em outra tela antes de saber da importação em andamento vai para ela", async () => {
    let answer = () => {};
    vi.mocked(apiGet).mockReturnValueOnce(new Promise((resolve) => { answer = () => resolve({ runningImportId: "job-7" }); }));
    render(withMenu("visible"));
    await userEvent.click(screen.getByRole("link", { name: "Outra tela" }));
    answer();
    await settle();
    expect(replace).not.toHaveBeenCalled();
  });

  it("quem saiu no meio de uma importação volta para ela pelo menu", async () => {
    search = "job=job-7";
    vi.mocked(apiGet).mockResolvedValue(runningJob);
    const { rerender } = render(screenIn("visible"));
    expect(await screen.findByRole("progressbar")).toBeInTheDocument();
    rerender(screenIn("hidden"));
    search = "";
    // Ela pode ter acabado enquanto isso: o relatório ainda não foi visto.
    vi.mocked(apiGet).mockResolvedValue({ runningImportId: null });
    rerender(screenIn("visible"));
    expect(replace).toHaveBeenCalledExactlyOnceWith("/importar?job=job-7");
  });

  it("rever um relatório antigo não faz a tela esquecer a importação em andamento", async () => {
    vi.mocked(apiGet).mockImplementation(async (path: string) => {
      if (path === "/api/invoices") return { runningImportId: null };
      if (path.endsWith("/files")) return [];
      return path.endsWith("job-antigo") ? { ...runningJob, id: "job-antigo", status: "COMPLETED" } : runningJob;
    });
    search = "job=job-7";
    const { rerender } = render(screenIn("visible"));
    expect(await screen.findByRole("progressbar")).toBeInTheDocument();
    search = "job=job-antigo";
    rerender(screenIn("visible"));
    expect(await screen.findByRole("heading", { name: "Relatório da importação" })).toBeInTheDocument();
    search = "";
    rerender(screenIn("visible"));
    await act(() => new Promise((done) => setTimeout(done, 20)));
    expect(replace).toHaveBeenCalledExactlyOnceWith("/importar?job=job-7");
  });

  it("quem já viu a importação acabar encontra a tela pronta para outro envio", async () => {
    search = "job=job-8";
    let status = "RUNNING";
    vi.mocked(apiGet).mockImplementation(async (path: string) => {
      if (path === "/api/invoices") return { runningImportId: null };
      return path.endsWith("/files") ? [] : { ...runningJob, id: "job-8", status };
    });
    const { rerender } = render(screenIn("visible"));
    expect(await screen.findByRole("progressbar")).toBeInTheDocument();
    status = "COMPLETED";
    expect(await screen.findByRole("heading", { name: "Relatório da importação" })).toBeInTheDocument();
    rerender(screenIn("hidden"));
    search = "";
    rerender(screenIn("visible"));
    await act(() => new Promise((done) => setTimeout(done, 20)));
    expect(replace).not.toHaveBeenCalled();
  });

  it("depois de apagar tudo, nenhuma tela guarda os números antigos", async () => {
    vi.mocked(apiDelete).mockResolvedValueOnce();
    client.setQueryData(["dashboard", {}], { summary: "antigo" });
    render(screenIn("visible"));
    await userEvent.click(screen.getByRole("button", { name: "Apagar todos os dados" }));
    await userEvent.click(screen.getByRole("button", { name: "Sim, apagar tudo" }));
    expect(await screen.findByText("Todos os dados foram apagados.")).toBeInTheDocument();
    expect(client.getQueryData(["dashboard", {}])).toBeUndefined();
  });
});
