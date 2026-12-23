import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Activity } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { DashboardScreen } from "./DashboardScreen";

const apiGet = vi.fn();
const downloadFile = vi.fn();
let search = "uf=RS";

vi.mock("next/navigation", () => ({
  useRouter: () => ({ push: vi.fn() }),
  useSearchParams: () => new URLSearchParams(search),
}));
vi.mock("@/lib/api", () => ({
  apiGet: (path: string, params?: unknown) => apiGet(path, params),
  apiUrl: (path: string) => `http://api.test${path}`,
  downloadFile: (path: string, params?: unknown) => downloadFile(path, params),
}));

const emptyDashboard = {
  summary: {
    invoiceCount: 0, supplierCount: 0, totalCents: 0, taxCents: 0, taxBurdenBasisPoints: 0,
    taxes: { icmsCents: 0, icmsStCents: 0, ipiCents: 0, pisCents: 0, cofinsCents: 0, approximateTaxesCents: 0 },
  },
  monthly: [], topSuppliers: [], topProducts: [], topNcm: [], cfops: [],
};

const dashboard = { ...emptyDashboard, summary: { ...emptyDashboard.summary, invoiceCount: 7, totalCents: 12345 } };
const filterOptions = { suppliers: [], ufs: ["RS"], minDate: null, maxDate: null };

function ui(client = new QueryClient({ defaultOptions: { queries: { retry: false } } })) {
  return (
    <QueryClientProvider client={client}>
      <DashboardScreen />
    </QueryClientProvider>
  );
}

beforeEach(() => {
  apiGet.mockReset();
  downloadFile.mockReset();
  search = "uf=RS";
});

describe("DashboardScreen", () => {
  it("avisa perto dos filtros quando /api/filters falha, sem esconder o painel, e permite tentar de novo", async () => {
    let filtersCalls = 0;
    apiGet.mockImplementation(async (path: string) => {
      if (path === "/api/dashboard") return emptyDashboard;
      filtersCalls += 1;
      if (filtersCalls === 1) throw new Error("falhou");
      return { suppliers: [], ufs: ["RS"], minDate: null, maxDate: null };
    });
    render(ui());
    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent("Não foi possível carregar as opções de filtro");
    expect(screen.getByText("Nenhuma nota encontrada para os filtros atuais.")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    await screen.findByRole("option", { name: "RS" });
    expect(screen.queryByRole("alert")).toBeNull();
  });

  describe("com uma importação em andamento", () => {
    afterEach(() => vi.useRealTimers());

    const advance = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms));
    const running = (count: number) => ({
      ...dashboard, runningImportId: "job-1", summary: { ...dashboard.summary, invoiceCount: count },
    });

    it("avisa que faltam notas e se atualiza até ela terminar", async () => {
      vi.useFakeTimers();
      let current: unknown = running(711);
      apiGet.mockImplementation(async (path: string) => (path === "/api/dashboard" ? current : filterOptions));
      render(ui());
      await advance(50);
      expect(screen.getByText("711")).toBeInTheDocument();
      expect(screen.getByRole("status")).toHaveTextContent("Importação em andamento");
      expect(screen.getByRole("link", { name: "Ver progresso" })).toHaveAttribute("href", "/importar?job=job-1");

      current = { ...running(1900), runningImportId: null };
      await advance(3000);
      expect(screen.getByText("1.900")).toBeInTheDocument();
      expect(screen.queryByText(/Importação em andamento/)).toBeNull();

      const calls = apiGet.mock.calls.length;
      await advance(10_000);
      expect(apiGet).toHaveBeenCalledTimes(calls);
    });

    it("quando ela termina, relê os fornecedores e as UFs dos filtros", async () => {
      vi.useFakeTimers();
      let current: unknown = running(1);
      let ufs = ["RS"];
      apiGet.mockImplementation(async (path: string) => (path === "/api/dashboard" ? current : { ...filterOptions, ufs }));
      render(ui());
      await advance(50);
      expect(screen.queryByRole("option", { name: "SP" })).toBeNull();
      current = { ...running(9), runningImportId: null };
      ufs = ["RS", "SP"];
      await advance(3000);
      expect(screen.getByRole("option", { name: "SP" })).toBeInTheDocument();
    });

    it("antes da primeira nota entrar, não oferece carregar o exemplo", async () => {
      search = "";
      vi.useFakeTimers();
      apiGet.mockImplementation(async (path: string) =>
        path === "/api/dashboard" ? { ...emptyDashboard, runningImportId: "job-1" } : filterOptions,
      );
      render(ui());
      await advance(50);
      expect(screen.getByRole("status")).toHaveTextContent("Importação em andamento");
      expect(screen.queryByText("Nenhuma nota importada ainda")).toBeNull();
    });
  });

  it("se o painel não carrega, os filtros continuam na tela para a pessoa mudar", async () => {
    apiGet.mockImplementation(async (path: string) => {
      if (path === "/api/dashboard") throw new Error("Servidor fora do ar");
      return filterOptions;
    });
    render(ui());
    expect(await screen.findByRole("alert")).toHaveTextContent("Servidor fora do ar");
    expect(screen.getByLabelText("UF")).toHaveValue("RS");
    expect(screen.getByRole("button", { name: "Limpar" })).toBeEnabled();
  });

  it("avisa quando os números na tela não puderam ser atualizados", async () => {
    let offline = false;
    apiGet.mockImplementation(async (path: string) => {
      if (offline) throw new Error("Servidor fora do ar");
      return path === "/api/dashboard" ? dashboard : filterOptions;
    });
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(ui(client));
    await screen.findByText(/123,45/);
    expect(screen.queryByRole("alert")).toBeNull();
    offline = true;
    await client.invalidateQueries({ queryKey: ["dashboard"] });
    expect(await screen.findByRole("alert")).toHaveTextContent("Os números abaixo são da última consulta. Servidor fora do ar");
    expect(screen.getByText(/123,45/)).toBeInTheDocument();
  });

  it("exporta só com os filtros que o painel mostra e avisa na página se falhar", async () => {
    search = "uf=RS&q=papel";
    apiGet.mockImplementation(async (path: string) => (path === "/api/dashboard" ? dashboard : filterOptions));
    downloadFile.mockRejectedValue(new Error("Servidor fora do ar"));
    render(ui());
    await userEvent.click(await screen.findByRole("button", { name: "Exportar Excel" }));
    expect(downloadFile).toHaveBeenCalledWith("/api/export.xlsx", { uf: "RS" });
    expect(await screen.findByRole("alert")).toHaveTextContent("Servidor fora do ar");
    expect(screen.getByRole("button", { name: "Exportar Excel" })).toBeEnabled();
  });

  it("ao sair e voltar, não repete o erro da última exportação", async () => {
    apiGet.mockImplementation(async (path: string) => (path === "/api/dashboard" ? dashboard : filterOptions));
    downloadFile.mockRejectedValue(new Error("Servidor fora do ar"));
    const client = new QueryClient();
    const screenIn = (mode: "visible" | "hidden") => (
      <QueryClientProvider client={client}>
        <Activity mode={mode}>
          <DashboardScreen />
        </Activity>
      </QueryClientProvider>
    );
    const { rerender } = render(screenIn("visible"));
    await userEvent.click(await screen.findByRole("button", { name: "Exportar Excel" }));
    expect(await screen.findByText(/Servidor fora do ar/)).toBeInTheDocument();
    rerender(screenIn("hidden"));
    rerender(screenIn("visible"));
    expect(screen.queryByText(/Servidor fora do ar/)).toBeNull();
  });

  /** Responde ao painel só quando o teste manda; os filtros respondem na hora. */
  function slowDashboard(quick?: (params: { uf?: string }) => unknown) {
    let answer: (value: unknown) => void = () => {};
    apiGet.mockImplementation(async (path: string, params: { uf?: string }) => {
      if (path !== "/api/dashboard") return filterOptions;
      return quick?.(params) ?? new Promise((resolve) => { answer = resolve; });
    });
    return (value: unknown) => answer(value);
  }

  it("ao limpar um filtro sem resultado, mantém os filtros na tela até a resposta chegar", async () => {
    const answer = slowDashboard((params) => (params.uf ? emptyDashboard : undefined));
    const client = new QueryClient();
    const { rerender } = render(ui(client));
    await screen.findByText("Nenhuma nota encontrada para os filtros atuais.");
    const field = screen.getByLabelText("De");
    search = "";
    rerender(ui(client));
    expect(screen.queryByText("Nenhuma nota importada ainda")).toBeNull();
    expect(screen.getByLabelText("De")).toBe(field);
    answer(dashboard);
    expect(await screen.findByText(/123,45/)).toBeInTheDocument();
    expect(screen.getByLabelText("De")).toBe(field);
  });

  it("depois de importar, espera os números novos em vez de dizer que falta importar", async () => {
    search = "";
    const answer = slowDashboard();
    const client = new QueryClient();
    client.setQueryData(["dashboard", {}], emptyDashboard);
    render(ui(client));
    expect(screen.queryByText("Nenhuma nota importada ainda")).toBeNull();
    expect(screen.getByText("Carregando painel…")).toBeInTheDocument();
    answer(dashboard);
    expect(await screen.findByText(/123,45/)).toBeInTheDocument();
  });

  it("se não dá para confirmar que não há notas, mostra o erro em vez de pedir para importar", async () => {
    search = "";
    apiGet.mockRejectedValue(new Error("Servidor fora do ar"));
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    client.setQueryData(["dashboard", {}], emptyDashboard);
    render(ui(client));
    expect(await screen.findByText("Servidor fora do ar")).toBeInTheDocument();
    expect(screen.queryByText("Nenhuma nota importada ainda")).toBeNull();
  });

  it("sem nenhuma nota no banco, convida a importar", async () => {
    search = "";
    apiGet.mockImplementation(async (path: string) => (path === "/api/dashboard" ? emptyDashboard : filterOptions));
    render(ui());
    expect(await screen.findByText("Nenhuma nota importada ainda")).toBeInTheDocument();
  });
});
