import { describe, expect, it } from "vitest";
import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { ImportReport } from "./ImportReport";
import type { ImportFileResult, ImportJob } from "@/lib/types";

const job: ImportJob = {
  id: "j1", status: "COMPLETED", origin: "UPLOAD", totalFiles: 3, processedFiles: 3,
  importedCount: 1, duplicateCount: 1, invalidCount: 1,
  createdAt: "2026-03-15T10:00:00Z", startedAt: null, finishedAt: null, failureMessage: null,
};
const files: ImportFileResult[] = [
  { index: 0, fileName: "ok.xml", outcome: "IMPORTED", message: null, accessKey: "k1", invoiceId: 42 },
  { index: 1, fileName: "dup.xml", outcome: "DUPLICATE", message: "Já importada", accessKey: "k2", invoiceId: null },
  { index: 2, fileName: "ruim.xml", outcome: "INVALID", message: "XML malformado", accessKey: null, invoiceId: null },
];

describe("ImportReport", () => {
  it("mostra contadores", () => {
    render(<ImportReport job={job} files={files} />);
    expect(screen.getByText("Importadas").parentElement).toHaveTextContent("1");
    expect(screen.getByText("Duplicadas").parentElement).toHaveTextContent("1");
    expect(screen.getByText("Inválidas").parentElement).toHaveTextContent("1");
  });
  it("separa os milhares, como o resto do app", () => {
    render(<ImportReport job={{ ...job, importedCount: 1900 }} files={files} />);
    expect(screen.getByText("Importadas").parentElement).toHaveTextContent("1.900");
    expect(screen.getByRole("tab", { name: "Importadas (1.900)" })).toBeInTheDocument();
  });
  it("filtra por situação e mostra o motivo", async () => {
    render(<ImportReport job={job} files={files} />);
    expect(screen.getAllByRole("row")).toHaveLength(4);
    await userEvent.click(screen.getByRole("tab", { name: /Inválidas/ }));
    const rows = screen.getAllByRole("row");
    expect(rows).toHaveLength(2);
    expect(within(rows[1]).getByText("ruim.xml")).toBeInTheDocument();
    expect(within(rows[1]).getByText("XML malformado")).toBeInTheDocument();
  });
  it("o teclado chega à lista, que rola de lado no celular", async () => {
    render(<ImportReport job={job} files={files} />);
    await userEvent.click(screen.getByRole("tab", { name: /Inválidas/ }));
    await userEvent.tab();
    expect(screen.getByRole("region", { name: "Arquivos da importação" })).toHaveFocus();
  });
  it("a seta direita muda a aba e move o foco", async () => {
    render(<ImportReport job={job} files={files} />);
    const first = screen.getByRole("tab", { name: /Todas/ });
    first.focus();
    await userEvent.keyboard("{ArrowRight}");
    const second = screen.getByRole("tab", { name: /Importadas/ });
    expect(second).toHaveAttribute("aria-selected", "true");
    expect(second).toHaveFocus();
    expect(screen.getAllByRole("row")).toHaveLength(2);
  });
  it("linka importadas para a nota", () => {
    render(<ImportReport job={job} files={files} />);
    expect(screen.getByRole("link", { name: /ok\.xml/ })).toHaveAttribute("href", "/notas/42");
  });
});
