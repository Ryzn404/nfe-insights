import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ApiError, apiGet } from "@/lib/api";
import { InvoiceDetailScreen } from "./InvoiceDetailScreen";

let search = "";
vi.mock("next/navigation", () => ({
  useParams: () => ({ id: "99999999999999999999" }),
  useSearchParams: () => new URLSearchParams(search),
}));
vi.mock("@/lib/api", async (orig) => {
  const api = await orig<typeof import("@/lib/api")>();
  return { ...api, apiGet: vi.fn(async () => { throw new api.ApiError(404, "Endereço não encontrado."); }) };
});

function ui() {
  return (
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retryDelay: 0 } } })}>
      <InvoiceDetailScreen />
    </QueryClientProvider>
  );
}

describe("InvoiceDetailScreen", () => {
  it("Voltar leva à mesma busca e página da lista", () => {
    search = "q=tintas&page=2";
    render(ui());
    expect(screen.getByRole("link", { name: /Voltar para as notas/ })).toHaveAttribute("href", "/notas?q=tintas&page=2");
  });

  it("aberta direto, volta para a lista inteira e explica a nota que não existe", async () => {
    search = "";
    render(ui());
    expect(screen.getByRole("link", { name: /Voltar para as notas/ })).toHaveAttribute("href", "/notas");
    expect(await screen.findByRole("alert")).toHaveTextContent("Nota não encontrada.");
  });

  it("pontua o CNPJ com letras e deixa como veio a identificação de quem é do exterior", async () => {
    const taxes = { icmsCents: 0, icmsStCents: 0, ipiCents: 0, pisCents: 0, cofinsCents: 0, approximateTaxesCents: 0 };
    vi.mocked(apiGet).mockResolvedValue({
      id: 1,
      accessKey: "35260312ABC34501DE35550010000001231123456782",
      number: 123,
      series: 1,
      issuedAt: "2026-03-15T10:30:00-03:00",
      issueDate: "2026-03-15",
      issuerDocument: "12ABC34501DE35",
      issuerName: "Nova Ltda",
      issuerUf: "SP",
      recipientDocument: "NL123456789B01", // VAT holandês: tem o formato de um CNPJ com letras
      recipientName: "Tulp BV",
      recipientUf: "EX",
      totalCents: 100,
      taxes,
      items: [],
    });
    render(ui());
    expect(await screen.findByText("12.ABC.345/01DE-35 · SP")).toBeInTheDocument();
    expect(screen.getByText("NL123456789B01 · EX")).toBeInTheDocument();
    expect(screen.getByText("3526 0312 ABC3 4501 DE35 5500 1000 0001 2311 2345 6782")).toBeInTheDocument();
  });

  it.each([
    ["enquanto carrega", () => new Promise(() => {}), "status", "Carregando nota…"],
    ["quando a nota não existe", () => Promise.reject(new ApiError(404, "")), "alert", "Nota não encontrada."],
    ["quando o servidor não responde", () => Promise.reject(new ApiError(0, "Sem conexão.")), "alert", "Sem conexão."],
  ])("tem título %s", async (_, answer, role, text) => {
    vi.mocked(apiGet).mockImplementation(answer);
    render(ui());
    expect(await screen.findByRole(role)).toHaveTextContent(text);
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Nota fiscal");
  });
});
