import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, apiGet, downloadFile } from "@/lib/api";
import type { ImportJob } from "@/lib/types";
import { uploadFiles } from "@/lib/upload";
import { ImportScreen } from "./ImportScreen";

const push = vi.fn();
let search = "";

vi.mock("next/navigation", () => ({
  useRouter: () => ({ push, replace: vi.fn() }),
  useSearchParams: () => new URLSearchParams(search),
}));
vi.mock("@/lib/api", async (orig) => ({
  ...(await orig<typeof import("@/lib/api")>()),
  apiDelete: vi.fn(() => new Promise(() => {})),
  apiGet: vi.fn(),
  downloadFile: vi.fn(),
}));
vi.mock("@/lib/upload", async (orig) => ({
  ...(await orig<typeof import("@/lib/upload")>()),
  uploadFiles: vi.fn(),
}));

beforeEach(() => {
  push.mockClear();
  search = "";
});

function ui() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return (
    <QueryClientProvider client={client}>
      <ImportScreen />
    </QueryClientProvider>
  );
}

describe("ImportScreen: confirmação de apagar", () => {
  it("ao abrir, o foco vai para Cancelar", async () => {
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Apagar todos os dados" }));
    expect(screen.getByRole("alertdialog")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Cancelar" })).toHaveFocus();
  });

  it("Esc cancela", async () => {
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Apagar todos os dados" }));
    await userEvent.keyboard("{Escape}");
    expect(screen.queryByRole("alertdialog")).toBeNull();
  });

  it("ao fechar, o foco volta para Apagar todos os dados", async () => {
    render(ui());
    const trigger = screen.getByRole("button", { name: "Apagar todos os dados" });
    await userEvent.click(trigger);
    await userEvent.click(screen.getByRole("button", { name: "Cancelar" }));
    expect(trigger).toHaveFocus();
    await userEvent.click(trigger);
    await userEvent.keyboard("{Escape}");
    expect(trigger).toHaveFocus();
  });
});

describe("ImportScreen: envio e acompanhamento", () => {
  it("não fica consultando uma importação que não existe", async () => {
    search = "job=00000000-0000-0000-0000-000000000000";
    vi.mocked(apiGet).mockRejectedValue(new ApiError(404, "Importação não encontrada."));
    render(ui());
    expect(await screen.findByText("Importação não encontrada.")).toBeInTheDocument();
    await act(() => new Promise((done) => setTimeout(done, 1200)));
    expect(apiGet).toHaveBeenCalledTimes(1);
  });

  it("quem saiu da tela durante o envio não é puxado de volta", async () => {
    let finish: (job: ImportJob) => void = () => {};
    vi.mocked(uploadFiles).mockReturnValue(new Promise((resolve) => { finish = resolve; }));
    const { unmount } = render(ui());
    await userEvent.upload(screen.getByLabelText("Escolher arquivos XML ou ZIP"), new File(["<NFe/>"], "a.xml"));
    expect(uploadFiles).toHaveBeenCalled();
    unmount();
    finish({ id: "abc" } as ImportJob);
    await new Promise((done) => setTimeout(done, 20));
    expect(push).not.toHaveBeenCalled();
  });

  it("soltar um arquivo fora da área não faz o navegador sair do app", () => {
    render(ui());
    for (const type of ["dragover", "drop"]) {
      const event = Object.assign(new Event(type, { bubbles: true, cancelable: true }), {
        dataTransfer: { types: ["Files"], files: [], dropEffect: "copy" },
      });
      document.body.dispatchEvent(event);
      expect(event.defaultPrevented).toBe(true);
    }
  });

  it("avisa na página quando o ZIP de demonstração não baixa", async () => {
    vi.mocked(downloadFile).mockRejectedValue(new ApiError(0, "Servidor fora do ar"));
    render(ui());
    await userEvent.click(screen.getByRole("button", { name: "Baixar ZIP de demonstração" }));
    expect(downloadFile).toHaveBeenCalledWith("/api/samples/demo.zip");
    expect(await screen.findByText("Servidor fora do ar")).toBeInTheDocument();
  });
});
