import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Activity } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { apiPost } from "@/lib/api";
import { EmptyState } from "./EmptyState";

const push = vi.fn();
vi.mock("next/navigation", () => ({ useRouter: () => ({ push }) }));
vi.mock("@/lib/api", () => ({ apiPost: vi.fn() }));

const client = new QueryClient();
const screenIn = (mode: "visible" | "hidden") => (
  <QueryClientProvider client={client}>
    <Activity mode={mode}>
      <EmptyState />
    </Activity>
  </QueryClientProvider>
);

beforeEach(() => push.mockClear());

describe("EmptyState", () => {
  it("abre a importação do exemplo assim que ela é criada", async () => {
    vi.mocked(apiPost).mockResolvedValueOnce({ id: "job-1" });
    render(screenIn("visible"));
    await userEvent.click(screen.getByRole("button", { name: "Carregar exemplo" }));
    await vi.waitFor(() => expect(push).toHaveBeenCalledExactlyOnceWith("/importar?job=job-1"));
  });

  it("quem saiu da tela enquanto o exemplo carregava não é puxado para outra", async () => {
    let finish = () => {};
    vi.mocked(apiPost).mockReturnValueOnce(new Promise((resolve) => { finish = () => resolve({ id: "job-2" }); }));
    const { rerender } = render(screenIn("visible"));
    await userEvent.click(screen.getByRole("button", { name: "Carregar exemplo" }));
    rerender(screenIn("hidden"));
    await act(async () => {
      finish();
      await new Promise((done) => setTimeout(done, 20));
    });
    expect(push).not.toHaveBeenCalled();
  });

  it("quem clica em outra tela no instante em que o exemplo é criado vai para ela", async () => {
    let finish = () => {};
    vi.mocked(apiPost).mockReturnValueOnce(new Promise((resolve) => { finish = () => resolve({ id: "job-3" }); }));
    render(
      <>
        <a href="/outra" onClick={(e) => e.preventDefault()}>Outra tela</a>
        {screenIn("visible")}
      </>,
    );
    await userEvent.click(screen.getByRole("button", { name: "Carregar exemplo" }));
    await userEvent.click(screen.getByRole("link", { name: "Outra tela" }));
    finish();
    await act(() => new Promise((done) => setTimeout(done, 20)));
    expect(push).not.toHaveBeenCalled();
  });
});
