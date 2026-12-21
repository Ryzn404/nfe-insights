import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { DashboardScreen } from "./DashboardScreen";

const replace = vi.fn();
const apiGet = vi.fn();

vi.mock("next/navigation", () => ({
  useRouter: () => ({ replace }),
  usePathname: () => "/",
  useSearchParams: () => new URLSearchParams("uf=RS"),
}));
vi.mock("@/lib/api", () => ({
  apiGet: (path: string, params?: unknown) => apiGet(path, params),
  apiUrl: (path: string) => `http://api.test${path}`,
}));

const emptyDashboard = {
  summary: {
    invoiceCount: 0, supplierCount: 0, totalCents: 0, taxCents: 0, taxBurdenBasisPoints: 0,
    taxes: { icmsCents: 0, icmsStCents: 0, ipiCents: 0, pisCents: 0, cofinsCents: 0, approximateTaxesCents: 0 },
  },
  monthly: [], topSuppliers: [], topProducts: [], topNcm: [], cfops: [],
};

function ui() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return (
    <QueryClientProvider client={client}>
      <DashboardScreen />
    </QueryClientProvider>
  );
}

beforeEach(() => apiGet.mockReset());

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
});
