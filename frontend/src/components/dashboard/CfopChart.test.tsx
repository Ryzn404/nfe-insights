import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { CfopChart } from "./CfopChart";

describe("CfopChart", () => {
  it("explica por que a soma difere do total comprado", () => {
    render(<CfopChart cfops={[{ cfop: "5102", description: "Venda", totalCents: 100, itemCount: 1 }]} />);
    expect(screen.getByText(/não inclui IPI, ICMS-ST, frete nem descontos/)).toBeInTheDocument();
  });
});
