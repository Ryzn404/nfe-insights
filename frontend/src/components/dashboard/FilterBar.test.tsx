import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { FilterBar } from "./FilterBar";

const replace = vi.fn();
let search = "";

vi.mock("next/navigation", () => ({
  useRouter: () => ({ replace }),
  usePathname: () => "/",
  useSearchParams: () => new URLSearchParams(search),
}));

const options = {
  suppliers: [
    { document: "11222333000181", name: "Alfa Ltda" },
    { document: "44555666000199", name: "Beta SA" },
  ],
  ufs: ["RS", "SP"],
  minDate: "2026-01-01",
  maxDate: "2026-06-30",
};

beforeEach(() => {
  replace.mockClear();
  search = "";
});

describe("FilterBar", () => {
  it("grava a data inicial na URL", () => {
    render(<FilterBar options={options} />);
    fireEvent.change(screen.getByLabelText("De"), { target: { value: "2026-02-01" } });
    expect(replace).toHaveBeenCalledWith("/?from=2026-02-01", { scroll: false });
  });

  it("grava fornecedor e UF mantendo os demais filtros", async () => {
    search = "from=2026-02-01";
    render(<FilterBar options={options} />);
    await userEvent.selectOptions(screen.getByLabelText("Fornecedor"), "44555666000199");
    expect(replace).toHaveBeenLastCalledWith("/?from=2026-02-01&issuer=44555666000199", { scroll: false });
    await userEvent.selectOptions(screen.getByLabelText("UF"), "SP");
    expect(replace).toHaveBeenLastCalledWith("/?from=2026-02-01&uf=SP", { scroll: false });
  });

  it("lê os valores iniciais da URL", () => {
    search = "to=2026-03-31&uf=RS";
    render(<FilterBar options={options} />);
    expect(screen.getByLabelText("Até")).toHaveValue("2026-03-31");
    expect(screen.getByLabelText("UF")).toHaveValue("RS");
  });

  it("Limpar remove todos os filtros e fica desabilitado sem filtros", async () => {
    const { unmount } = render(<FilterBar options={options} />);
    expect(screen.getByRole("button", { name: "Limpar" })).toBeDisabled();
    unmount();
    search = "from=2026-02-01&uf=RS";
    render(<FilterBar options={options} />);
    await userEvent.click(screen.getByRole("button", { name: "Limpar" }));
    expect(replace).toHaveBeenCalledWith("/", { scroll: false });
  });

  it("depois de Limpar, o foco vai para o primeiro campo dos filtros", async () => {
    search = "from=2026-02-01&uf=RS";
    const { rerender } = render(<FilterBar options={options} />);
    const clear = screen.getByRole("button", { name: "Limpar" });
    await userEvent.click(clear);
    search = "";
    rerender(<FilterBar options={options} />);
    expect(clear).toBeDisabled();
    expect(screen.getByLabelText("De")).toHaveFocus();
  });
});
