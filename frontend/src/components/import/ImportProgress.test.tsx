import { describe, expect, it } from "vitest";
import { render, screen } from "@testing-library/react";
import { ImportProgress } from "./ImportProgress";

describe("ImportProgress", () => {
  it("mostra fase de envio com porcentagem", () => {
    render(<ImportProgress phase="uploading" uploadPercent={42} />);
    expect(screen.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "42");
    expect(screen.getAllByText(/Enviando/)[0]).toHaveTextContent("42%");
  });
  it("mostra fase de processamento em aria-live", () => {
    render(<ImportProgress phase="processing" processed={30} total={300} />);
    expect(screen.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "10");
    expect(document.querySelector("[aria-live='polite']")).toHaveTextContent("Processando 30 de 300 arquivos");
  });
  it("só atualiza a região live a cada 10 pontos percentuais", () => {
    const { rerender } = render(<ImportProgress phase="uploading" uploadPercent={12} />);
    const live = () => document.querySelector("[aria-live='polite']") as HTMLElement;
    expect(live()).toHaveTextContent("Enviando arquivos… 12%");
    rerender(<ImportProgress phase="uploading" uploadPercent={15} />);
    expect(live()).toHaveTextContent("Enviando arquivos… 12%");
    expect(screen.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "15");
    rerender(<ImportProgress phase="uploading" uploadPercent={19} />);
    expect(live()).toHaveTextContent("Enviando arquivos… 12%");
    rerender(<ImportProgress phase="uploading" uploadPercent={20} />);
    expect(live()).toHaveTextContent("Enviando arquivos… 20%");
  });
  it("anuncia quando a fase muda", () => {
    const { rerender } = render(<ImportProgress phase="uploading" uploadPercent={100} />);
    rerender(<ImportProgress phase="processing" processed={1} total={300} />);
    expect(document.querySelector("[aria-live='polite']")).toHaveTextContent("Processando 1 de 300 arquivos");
  });
});
