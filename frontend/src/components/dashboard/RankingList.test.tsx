import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { RankingList } from "./RankingList";

const items = [
  { key: "a", label: "Fornecedor A", detail: "3 notas", totalCents: 5000 },
  { key: "b", label: "Fornecedor B", detail: "9 notas", totalCents: 20000 },
  { key: "c", label: "Fornecedor C", detail: "1 nota", totalCents: 10000 },
];

describe("RankingList", () => {
  it("ordena do maior para o menor valor", () => {
    render(<RankingList label="Top fornecedores" items={items} />);
    const rows = within(screen.getByRole("list", { name: "Top fornecedores" })).getAllByRole("listitem");
    expect(rows.map((r) => within(r).getByTestId("ranking-label").textContent)).toEqual([
      "Fornecedor B",
      "Fornecedor C",
      "Fornecedor A",
    ]);
  });

  it("desenha a barra proporcional ao maior valor", () => {
    render(<RankingList label="Top fornecedores" items={items} />);
    const widths = screen.getAllByTestId("ranking-bar").map((bar) => (bar as HTMLElement).style.width);
    expect(widths).toEqual(["100%", "50%", "25%"]);
  });

  it("mostra o valor formatado e o detalhe", () => {
    render(<RankingList label="Top fornecedores" items={items} />);
    expect(screen.getByText("R$ 200,00")).toBeInTheDocument();
    expect(screen.getByText("9 notas")).toBeInTheDocument();
  });

  it("mostra mensagem quando não há itens", () => {
    render(<RankingList label="Top fornecedores" items={[]} />);
    expect(screen.getByText("Sem dados para os filtros atuais.")).toBeInTheDocument();
  });
});
