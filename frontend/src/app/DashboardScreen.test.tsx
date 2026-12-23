import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Activity } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { DashboardScreen } from "./DashboardScreen";

const replace = vi.fn();
const apiGet = vi.fn();
const downloadFile = vi.fn();
let search = "uf=RS";

vi.mock("next/navigation", () => ({
  useRouter: () => ({ replace }),
  usePathname: () => "/",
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
});
