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
