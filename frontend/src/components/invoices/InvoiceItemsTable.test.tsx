import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { InvoiceItemsTable } from "./InvoiceItemsTable";
import type { InvoiceItem } from "@/lib/types";

const item: InvoiceItem = {
  itemNumber: 1,
  productCode: "P-01",
  description: "Parafuso sextavado",
  ncm: "73181500",
  cfop: "5102",
  unit: "CX",
  quantity: "12.5000",
  unitPrice: "3.1234567890",
  totalCents: 3904,
  taxes: { icmsCents: 700, icmsStCents: 0, ipiCents: 0, pisCents: 64, cofinsCents: 297, approximateTaxesCents: 0 },
};

describe("InvoiceItemsTable", () => {
  it("formata quantidade e preço unitário sem arredondar e o total em reais", () => {
    render(<InvoiceItemsTable items={[item]} />);
    const cells = within(screen.getAllByRole("row")[1]).getAllByRole("cell").map((c) => (c.textContent ?? "").replace(/\u00a0/g, " "));
    expect(cells).toContain("12,5 CX");
    expect(cells).toContain("R$ 3,123456789");
    expect(cells).toContain("R$ 39,04");
    expect(cells).toContain("73181500");
  });

  it("mostra todos os itens mesmo se a nota repetir o número do item", () => {
    const warnings = vi.spyOn(console, "error").mockImplementation(() => {});
    render(<InvoiceItemsTable items={[item, { ...item, description: "Porca sextavada" }]} />);
    expect(screen.getByText("Parafuso sextavado")).toBeInTheDocument();
    expect(screen.getByText("Porca sextavada")).toBeInTheDocument();
    expect(warnings).not.toHaveBeenCalled();
    warnings.mockRestore();
  });

  it("o teclado chega à tabela, que rola de lado no celular", async () => {
    render(<InvoiceItemsTable items={[]} />);
    await userEvent.tab();
    expect(screen.getByRole("region", { name: "Itens da nota" })).toHaveFocus();
  });
});
