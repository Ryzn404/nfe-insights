import { useRouter } from "next/navigation";
import { useEffect, useMemo, useRef } from "react";

/**
 * Router para quando a própria tela decide navegar, como no fim de um envio. Se a pessoa já clicou em outra tela, vale
 * a escolha dela: o Next só troca quando a outra fica pronta e, até lá, um push daqui tomaria o lugar.
 */
export function useYieldingRouter() {
  const router = useRouter();
  const leaving = useRef(false);
  const postponed = useRef<(() => void) | null>(null);

  useEffect(() => {
    const here = window.location.pathname;

    function goingTo(path: string) {
      leaving.current = path !== here;
      if (leaving.current) return;
      // Desistiu de sair: o que tinha ficado para depois volta a valer.
      postponed.current?.();
      postponed.current = null;
    }

    function onClick(event: MouseEvent) {
      // O Link cancela o clique que ele mesmo trata. Com Ctrl, por exemplo, a outra tela abre em outra aba.
      if (!event.defaultPrevented || !(event.target instanceof Element)) return;
      const link = event.target.closest("a");
      if (link) goingTo(link.pathname);
    }

    const onPopState = () => goingTo(window.location.pathname);
    window.addEventListener("click", onClick);
    window.addEventListener("popstate", onPopState);
    return () => {
      leaving.current = false;
      postponed.current = null;
      window.removeEventListener("click", onClick);
      window.removeEventListener("popstate", onPopState);
    };
  }, []);

  return useMemo(() => {
    function unlessLeaving(navigate: () => void) {
      if (leaving.current) postponed.current = navigate;
      else navigate();
    }
    return {
      push: (href: string) => unlessLeaving(() => router.push(href)),
      replace: (href: string) => unlessLeaving(() => router.replace(href)),
    };
  }, [router]);
}
