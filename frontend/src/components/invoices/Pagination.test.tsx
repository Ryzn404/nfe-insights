import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { describe, expect, it, vi } from "vitest";
import { Pagination } from "./Pagination";

describe("Pagination", () => {
  it("desabilita Anterior na primeira página", () => {
    render(<Pagination page={0} totalPages={3} totalElements={50} onPageChange={() => {}} />);
    expect(screen.getByRole("button", { name: "Anterior" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Próxima" })).toBeEnabled();
    expect(screen.getByText(/Página 1 de 3/)).toBeInTheDocument();
  });

  it("desabilita Próxima na última página", () => {
    render(<Pagination page={2} totalPages={3} totalElements={50} onPageChange={() => {}} />);
    expect(screen.getByRole("button", { name: "Próxima" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Anterior" })).toBeEnabled();
  });

  it("ao chegar na última página, o foco sai do botão desabilitado para Anterior", async () => {
    function Harness() {
      const [page, setPage] = useState(1);
      return <Pagination page={page} totalPages={3} totalElements={50} onPageChange={setPage} />;
    }
    render(<Harness />);
    await userEvent.click(screen.getByRole("button", { name: "Próxima" }));
    expect(screen.getByRole("button", { name: "Próxima" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Anterior" })).toHaveFocus();
  });

  it("ao chegar na primeira página, o foco vai para Próxima", async () => {
    function Harness() {
      const [page, setPage] = useState(1);
      return <Pagination page={page} totalPages={3} totalElements={50} onPageChange={setPage} />;
    }
    render(<Harness />);
    await userEvent.click(screen.getByRole("button", { name: "Anterior" }));
    expect(screen.getByRole("button", { name: "Anterior" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Próxima" })).toHaveFocus();
  });

  it("chama onPageChange com o índice da página", async () => {
    const onPageChange = vi.fn();
    render(<Pagination page={1} totalPages={3} totalElements={50} onPageChange={onPageChange} />);
    await userEvent.click(screen.getByRole("button", { name: "Próxima" }));
    expect(onPageChange).toHaveBeenCalledWith(2);
    await userEvent.click(screen.getByRole("button", { name: "Anterior" }));
    expect(onPageChange).toHaveBeenCalledWith(0);
  });
});
