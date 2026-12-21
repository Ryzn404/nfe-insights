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
vi.mock("@/lib/api", () => ({
  apiGet: vi.fn(async () => ({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 })),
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
});
