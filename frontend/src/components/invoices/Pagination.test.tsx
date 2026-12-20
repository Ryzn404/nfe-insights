import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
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

  it("chama onPageChange com o índice da página", async () => {
    const onPageChange = vi.fn();
    render(<Pagination page={1} totalPages={3} totalElements={50} onPageChange={onPageChange} />);
    await userEvent.click(screen.getByRole("button", { name: "Próxima" }));
    expect(onPageChange).toHaveBeenCalledWith(2);
    await userEvent.click(screen.getByRole("button", { name: "Anterior" }));
    expect(onPageChange).toHaveBeenCalledWith(0);
  });
});
