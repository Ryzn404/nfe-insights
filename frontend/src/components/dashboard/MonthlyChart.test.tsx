import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { MonthlyChart } from "./MonthlyChart";

describe("MonthlyChart", () => {
  it("o desenho escondido do leitor de tela também fica fora da ordem do teclado", () => {
    const { container } = render(<MonthlyChart data={[{ month: "2026-01", totalCents: 1000, invoiceCount: 1 }]} />);
    const drawing = container.querySelector('[aria-hidden="true"]');
    expect(drawing?.querySelector("svg")).not.toBeNull();
    expect(drawing?.querySelectorAll('[tabindex="0"]')).toHaveLength(0);
  });
});
