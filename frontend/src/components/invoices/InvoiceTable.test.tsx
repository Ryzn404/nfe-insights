import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { InvoiceTable } from "./InvoiceTable";
import type { InvoiceSummary } from "@/lib/types";

const invoice: InvoiceSummary = {
  id: 7,
  accessKey: "35260311222333000181550010000001231000001230",
  number: 123,
  series: 1,
  issueDate: "2026-03-15",
  issuerDocument: "11222333000181",
  issuerName: "Alfa Ltda",
  issuerUf: "SP",
  itemCount: 4,
  totalCents: 123456,
};

const norm = (s: string | null) => (s ?? "").replace(/\u00a0/g, " ");

describe("InvoiceTable", () => {
  it("mostra data, número/série, emitente, CNPJ, UF, itens e valor formatados", () => {
    render(<InvoiceTable invoices={[invoice]} />);
    const row = screen.getAllByRole("row")[1];
    const cells = within(row).getAllByRole("cell").map((c) => norm(c.textContent));
    expect(cells[0]).toBe("15/03/2026");
    expect(cells[1]).toBe("123 / 1");
    expect(cells[2]).toContain("Alfa Ltda");
    expect(cells[2]).toContain("11.222.333/0001-81");
    expect(cells[3]).toBe("SP");
    expect(cells[4]).toBe("4");
    expect(cells[5]).toBe("R$ 1.234,56");
  });

  it("leva ao detalhe da nota", () => {
    render(<InvoiceTable invoices={[invoice]} />);
    expect(screen.getByRole("link", { name: /123/ })).toHaveAttribute("href", "/notas/7");
  });

  it("o nome do link contém o texto visível, para quem navega por voz", () => {
    render(<InvoiceTable invoices={[invoice]} />);
    const link = screen.getByRole("link");
    expect(link).toHaveTextContent("123 / 1");
    expect(link).toHaveAccessibleName("Abrir nota 123 / 1");
  });

  it("mostra mensagem quando a lista está vazia", () => {
    render(<InvoiceTable invoices={[]} />);
    expect(screen.getByText("Nenhuma nota encontrada.")).toBeInTheDocument();
  });
});
