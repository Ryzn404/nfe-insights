import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { KpiCards } from "./KpiCards";
import type { DashboardResponse } from "@/lib/types";

const norm = (s: string | null) => (s ?? "").replace(/\u00a0/g, " ");

const summary: DashboardResponse["summary"] = {
  invoiceCount: 1234,
  supplierCount: 42,
  totalCents: 123456789,
  taxes: { icmsCents: 1, icmsStCents: 0, ipiCents: 0, pisCents: 0, cofinsCents: 0, approximateTaxesCents: 0 },
  taxCents: 2141500,
  taxBurdenBasisPoints: 1735,
};

function valueOf(label: string) {
  const term = screen.getByText(label);
  return norm(within(term.closest("div") as HTMLElement).getByTestId("kpi-value").textContent);
}

describe("KpiCards", () => {
  it("formata centavos como reais e pontos-base como percentual", () => {
    render(<KpiCards summary={summary} />);
    expect(valueOf("Total comprado")).toBe("R$ 1.234.567,89");
    expect(valueOf("Impostos")).toBe("R$ 21.415,00");
    expect(valueOf("Carga tributária")).toBe("17,35%");
  });

  it("cada grupo do dl é um único div com dt e dd, e a dica fica dentro do dd", () => {
    const { container } = render(<KpiCards summary={summary} />);
    const dl = container.querySelector("dl") as HTMLElement;
    for (const child of Array.from(dl.children)) {
      expect(child.tagName).toBe("DIV");
      expect(child.querySelectorAll(":scope > dt")).toHaveLength(1);
      expect(child.querySelectorAll(":scope > dd").length).toBeGreaterThanOrEqual(1);
      expect(child.querySelector("p")).toBeNull();
    }
    const term = screen.getByText("Carga tributária");
    const group = term.parentElement as HTMLElement;
    expect(within(group).getByText("Impostos sobre o total").closest("dd")).not.toBeNull();
  });

  it("mostra contagens de notas e fornecedores", () => {
    render(<KpiCards summary={summary} />);
    expect(valueOf("Notas")).toBe("1.234");
    expect(valueOf("Fornecedores")).toBe("42");
  });
});
