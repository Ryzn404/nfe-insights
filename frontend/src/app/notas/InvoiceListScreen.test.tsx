import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { InvoiceListScreen } from "./InvoiceListScreen";

/** A URL é a do jsdom; o hook falso só a relê quando a tela renderiza de novo. */
const at = (query: string) => window.history.replaceState(null, "", query ? `/notas?${query}` : "/notas");

vi.mock("next/navigation", () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
}));
const emptyPage = { content: [] as unknown[], page: 0, size: 20, totalElements: 0, totalPages: 0 };
const apiGet = vi.fn(async (path: string, params: Record<string, unknown>) => ({ ...emptyPage, path, params }));
vi.mock("@/lib/api", () => ({
  apiGet: (path: string, params: Record<string, unknown>) => apiGet(path, params),
}));

function ui(client = new QueryClient({ defaultOptions: { queries: { retry: false } } })) {
  return (
    <QueryClientProvider client={client}>
      <InvoiceListScreen />
    </QueryClientProvider>
  );
}

beforeEach(() => {
  apiGet.mockClear();
  at("");
});

describe("InvoiceListScreen", () => {
  it("sincroniza o campo de busca quando o q da URL muda", async () => {
    at("q=abc");
    const { rerender } = render(ui());
    const field = screen.getByLabelText(/Buscar por/);
    expect(field).toHaveValue("abc");
    at("");
    rerender(ui());
    await waitFor(() => expect(field).toHaveValue(""));
    at("q=xyz");
    rerender(ui());
    await waitFor(() => expect(field).toHaveValue("xyz"));
  });

  it("com uma importação em andamento, avisa e se atualiza até ela terminar", async () => {
    vi.useFakeTimers();
    const advance = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms));
    let extra: object = { totalElements: 97, totalPages: 5, runningImportId: "job-1" };
    apiGet.mockImplementation(async (path, params) => ({ ...emptyPage, ...extra, path, params }));
    try {
      render(ui());
      await advance(50);
      expect(screen.getByText(/97 notas/)).toBeInTheDocument();
      expect(screen.getByText(/Importação em andamento/)).toHaveAttribute("role", "status");
      extra = { totalElements: 300, totalPages: 15, runningImportId: null };
      await advance(3000);
      expect(screen.getByText(/300 notas/)).toBeInTheDocument();
      expect(screen.queryByText(/Importação em andamento/)).toBeNull();
    } finally {
      vi.useRealTimers();
      apiGet.mockImplementation(async (path, params) => ({ ...emptyPage, path, params }));
    }
  });

  it("depois de Limpar, o foco vai para o campo de busca", async () => {
    at("q=abc");
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Limpar" }));
    expect(window.location.search).toBe("");
    expect(screen.getByLabelText(/Buscar por/)).toHaveFocus();
  });

  it("usa da URL só a busca e uma página que a API aceita", async () => {
    at("q=tintas&uf=SP&from=2026-01-01&page=99999999999");
    render(ui());
    await waitFor(() => expect(apiGet).toHaveBeenCalled());
    expect(apiGet).toHaveBeenCalledWith("/api/invoices", { q: "tintas", page: 2_147_483_646, size: 20 });
  });

  it("numa página que não existe, oferece a última sem mostrar uma contagem absurda", async () => {
    at("page=99");
    apiGet.mockResolvedValue({ ...emptyPage, page: 98, totalElements: 300, totalPages: 15 } as never);
    render(ui());
    await userEvent.click(await screen.findByRole("button", { name: "Ir para a última página" }));
    expect(window.location.search).toBe("?page=15");
    expect(screen.queryByText(/Página 99/)).toBeNull();
  });

  it("a nota aberta guarda a busca e a página para o caminho de volta", async () => {
    at("q=tintas&page=2");
    apiGet.mockResolvedValue({
      ...emptyPage, page: 1, totalElements: 21, totalPages: 2,
      content: [{ id: 7, accessKey: "1", number: 123, series: 1, issueDate: "2026-03-15", issuerDocument: "11222333000181", issuerName: "Tintas", issuerUf: "SP", itemCount: 1, totalCents: 100 }],
    } as never);
    render(ui());
    expect(await screen.findByRole("link", { name: /123/ })).toHaveAttribute("href", "/notas/7?q=tintas&page=2");
  });

  it("avisa quando a lista na tela não pôde ser atualizada", async () => {
    apiGet.mockResolvedValue({ ...emptyPage } as never);
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(<QueryClientProvider client={client}><InvoiceListScreen /></QueryClientProvider>);
    await screen.findByText("Nenhuma nota encontrada.");
    apiGet.mockRejectedValue(new Error("Servidor fora do ar"));
    await client.invalidateQueries();
    expect(await screen.findByRole("alert")).toHaveTextContent("A lista abaixo é da última consulta. Servidor fora do ar");
  });

  it("depois de importar, espera a lista nova em vez de dizer que não há nota", () => {
    const client = new QueryClient();
    client.setQueryData(["invoices", {}, 0], emptyPage);
    apiGet.mockReturnValueOnce(new Promise(() => {}));
    render(ui(client));
    expect(screen.queryByText("Nenhuma nota encontrada.")).toBeNull();
    expect(screen.getByText("Carregando notas…")).toBeInTheDocument();
  });
});
