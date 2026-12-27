import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { FilterBar } from "./FilterBar";

/** A URL é a do jsdom; o hook falso só a relê quando a tela renderiza de novo. */
const at = (query: string) => window.history.replaceState(null, "", query ? `/?${query}` : "/");

vi.mock("next/navigation", () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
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
  at("");
});

describe("FilterBar", () => {
  it("grava a data inicial na URL", () => {
    render(<FilterBar options={options} />);
    fireEvent.change(screen.getByLabelText("De"), { target: { value: "2026-02-01" } });
    expect(window.location.search).toBe("?from=2026-02-01");
  });

  it("grava fornecedor e UF mantendo os demais filtros", async () => {
    at("from=2026-02-01");
    render(<FilterBar options={options} />);
    await userEvent.selectOptions(screen.getByLabelText("Fornecedor"), "44555666000199");
    expect(window.location.search).toBe("?from=2026-02-01&issuer=44555666000199");
    await userEvent.selectOptions(screen.getByLabelText("UF"), "SP");
    expect(window.location.search).toBe("?from=2026-02-01&issuer=44555666000199&uf=SP");
  });

  it("dois filtros trocados em seguida valem os dois, mesmo antes de a tela acompanhar a URL", () => {
    render(<FilterBar options={options} />);
    fireEvent.change(screen.getByLabelText("De"), { target: { value: "2026-02-01" } });
    fireEvent.change(screen.getByLabelText("Até"), { target: { value: "2026-03-31" } });
    expect(window.location.search).toBe("?from=2026-02-01&to=2026-03-31");
  });

  it("lê os valores iniciais da URL", () => {
    at("to=2026-03-31&uf=RS");
    render(<FilterBar options={options} />);
    expect(screen.getByLabelText("Até")).toHaveValue("2026-03-31");
    expect(screen.getByLabelText("UF")).toHaveValue("RS");
  });

  it("Limpar remove todos os filtros e fica desabilitado sem filtros", async () => {
    const { unmount } = render(<FilterBar options={options} />);
    expect(screen.getByRole("button", { name: "Limpar" })).toBeDisabled();
    unmount();
    at("from=2026-02-01&uf=RS");
    render(<FilterBar options={options} />);
    await userEvent.click(screen.getByRole("button", { name: "Limpar" }));
    expect(window.location.search).toBe("");
  });

  it("depois de Limpar, o foco vai para o primeiro campo dos filtros", async () => {
    at("from=2026-02-01&uf=RS");
    const { rerender } = render(<FilterBar options={options} />);
    const clear = screen.getByRole("button", { name: "Limpar" });
    await userEvent.click(clear);
    at("");
    rerender(<FilterBar options={options} />);
    expect(clear).toBeDisabled();
    expect(screen.getByLabelText("De")).toHaveFocus();
  });

  it("digitar o ano dígito a dígito só filtra quando a data está completa", () => {
    render(<FilterBar options={options} />);
    const field = screen.getByLabelText("De");
    for (const partial of ["0002-06-01", "0020-06-01", "0202-06-01"]) {
      fireEvent.change(field, { target: { value: partial } });
      expect(field).toHaveValue(partial);
    }
    expect(window.location.search).toBe("");
    fireEvent.change(field, { target: { value: "2026-06-01" } });
    expect(window.location.search).toBe("?from=2026-06-01");
  });

  it("ano digitado com dois dígitos vira 20xx ao sair do campo", () => {
    render(<FilterBar options={options} />);
    const field = screen.getByLabelText("Até");
    fireEvent.change(field, { target: { value: "0026-06-30" } });
    fireEvent.blur(field);
    expect(field).toHaveValue("2026-06-30");
    expect(window.location.search).toBe("?to=2026-06-30");
  });

  it("data pela metade volta ao filtro atual ao sair do campo", () => {
    at("from=2026-02-01");
    render(<FilterBar options={options} />);
    const field = screen.getByLabelText("De");
    fireEvent.change(field, { target: { value: "0202-02-01" } });
    fireEvent.blur(field);
    expect(field).toHaveValue("2026-02-01");
    expect(window.location.search).toBe("?from=2026-02-01");
  });

  it("mantém escolhido o fornecedor com letras no CNPJ", () => {
    at("issuer=12ABC34501DE35");
    const suppliers = [...options.suppliers, { document: "12ABC34501DE35", name: "Nova Ltda" }];
    render(<FilterBar options={{ ...options, suppliers }} />);
    expect(screen.getByLabelText("Fornecedor")).toHaveDisplayValue("Nova Ltda (12.ABC.345/01DE-35)");
  });

  it("mostra o fornecedor e a UF da URL mesmo fora das opções", () => {
    at("issuer=99888777000166&uf=AC");
    render(<FilterBar options={options} />);
    expect(screen.getByLabelText("Fornecedor")).toHaveDisplayValue("99.888.777/0001-66");
    expect(screen.getByLabelText("UF")).toHaveDisplayValue("AC");
  });
});
