import { describe, expect, it } from "vitest";
import { render, screen } from "@testing-library/react";
import { ImportProgress } from "./ImportProgress";

describe("ImportProgress", () => {
  it("mostra fase de envio com porcentagem", () => {
    render(<ImportProgress phase="uploading" uploadPercent={42} />);
    expect(screen.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "42");
    expect(screen.getByText(/Enviando/)).toHaveTextContent("42%");
  });
  it("mostra fase de processamento em aria-live", () => {
    render(<ImportProgress phase="processing" processed={30} total={300} />);
    expect(screen.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "10");
    const live = screen.getByText(/Processando 30 de 300 arquivos/);
    expect(live.closest("[aria-live='polite']")).not.toBeNull();
  });
});
