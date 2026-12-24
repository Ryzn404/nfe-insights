import { renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { useYieldingRouter } from "./useYieldingRouter";

const router = { push: vi.fn(), replace: vi.fn() };
vi.mock("next/navigation", () => ({ useRouter: () => router }));

function browserGoesTo(url: string) {
  window.history.replaceState(null, "", url);
  window.dispatchEvent(new PopStateEvent("popstate"));
}

beforeEach(() => {
  router.push.mockClear();
  window.history.replaceState(null, "", "/importar");
});

describe("useYieldingRouter", () => {
  it("o voltar do navegador para outra tela vale mais que a navegação daqui", () => {
    const { result } = renderHook(useYieldingRouter);
    browserGoesTo("/notas");
    result.current.push("/importar?job=1");
    expect(router.push).not.toHaveBeenCalled();
  });

  it("avançar de volta antes de a outra tela abrir solta a navegação que ficou para depois", () => {
    const { result } = renderHook(useYieldingRouter);
    browserGoesTo("/notas");
    result.current.push("/importar?job=1");
    browserGoesTo("/importar");
    expect(router.push).toHaveBeenCalledExactlyOnceWith("/importar?job=1");
  });

  it("voltar para outro endereço da mesma tela não segura a navegação", () => {
    const { result } = renderHook(useYieldingRouter);
    browserGoesTo("/importar?job=0");
    result.current.push("/importar?job=1");
    expect(router.push).toHaveBeenCalledExactlyOnceWith("/importar?job=1");
  });

  it("abrir outra tela em outra aba não segura a navegação", () => {
    const { result } = renderHook(useYieldingRouter);
    const link = document.body.appendChild(document.createElement("a"));
    link.href = "/notas";
    // Com Ctrl, o Link deixa o clique para o navegador. Aqui ele só é cancelado depois, porque o jsdom não navega.
    window.addEventListener("click", (e) => e.preventDefault(), { once: true });
    link.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true, ctrlKey: true }));
    link.remove();
    result.current.push("/importar?job=1");
    expect(router.push).toHaveBeenCalledExactlyOnceWith("/importar?job=1");
  });
});
