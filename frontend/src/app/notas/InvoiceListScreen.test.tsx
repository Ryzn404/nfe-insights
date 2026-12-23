import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { InvoiceListScreen } from "./InvoiceListScreen";

const replace = vi.fn();
let search = "";

vi.mock("next/navigation", () => ({
  useRouter: () => ({ replace }),
  usePathname: () => "/notas",
  useSearchParams: () => new URLSearchParams(search),
}));
const emptyPage = { content: [] as unknown[], page: 0, size: 20, totalElements: 0, totalPages: 0 };
const apiGet = vi.fn(async (path: string, params: Record<string, unknown>) => ({ ...emptyPage, path, params }));
vi.mock("@/lib/api", () => ({
  apiGet: (path: string, params: Record<string, unknown>) => apiGet(path, params),
}));

function ui() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return (
    <QueryClientProvider client={client}>
      <InvoiceListScreen />
    </QueryClientProvider>
  );
}

beforeEach(() => {
  replace.mockClear();
  apiGet.mockClear();
  search = "";
});

describe("InvoiceListScreen", () => {
  it("sincroniza o campo de busca quando o q da URL muda", async () => {
    search = "q=abc";
    const { rerender } = render(ui());
    const field = screen.getByLabelText(/Buscar por/);
    expect(field).toHaveValue("abc");
    search = "";
    rerender(ui());
    await waitFor(() => expect(field).toHaveValue(""));
    search = "q=xyz";
    rerender(ui());
    await waitFor(() => expect(field).toHaveValue("xyz"));
  });

  it("depois de Limpar, o foco vai para o campo de busca", async () => {
    search = "q=abc";
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Limpar" }));
    expect(replace).toHaveBeenCalledWith("/notas", { scroll: false });
    expect(screen.getByLabelText(/Buscar por/)).toHaveFocus();
  });

  it("usa da URL só a busca e uma página que a API aceita", async () => {
    search = "q=tintas&uf=SP&from=2026-01-01&page=99999999999";
    render(ui());
    await waitFor(() => expect(apiGet).toHaveBeenCalled());
    expect(apiGet).toHaveBeenCalledWith("/api/invoices", { q: "tintas", page: 2_147_483_646, size: 20 });
  });

  it("numa página que não existe, oferece a última sem mostrar uma contagem absurda", async () => {
    search = "page=99";
    apiGet.mockResolvedValue({ ...emptyPage, page: 98, totalElements: 300, totalPages: 15 } as never);
    render(ui());
    await userEvent.click(await screen.findByRole("button", { name: "Ir para a última página" }));
    expect(replace).toHaveBeenCalledWith("/notas?page=15", { scroll: false });
    expect(screen.queryByText(/Página 99/)).toBeNull();
  });

  it("a nota aberta guarda a busca e a página para o caminho de volta", async () => {
    search = "q=tintas&page=2";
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
});
