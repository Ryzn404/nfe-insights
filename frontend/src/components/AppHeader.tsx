"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { Suspense } from "react";

const links = [
  { href: "/", label: "Painel" },
  { href: "/notas", label: "Notas" },
  { href: "/importar", label: "Importar" },
];

/** usePathname é dado de runtime em rotas dinâmicas (/notas/[id]); o Suspense mantém o shell estático. */
export function AppHeader() {
  return (
    <Suspense fallback={<HeaderShell pathname="" />}>
      <CurrentHeader />
    </Suspense>
  );
}

function CurrentHeader() {
  return <HeaderShell pathname={usePathname()} />;
}

function HeaderShell({ pathname }: { pathname: string }) {
  return (
    <header className="border-b border-slate-200 bg-white">
      <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-x-6 gap-y-2 px-4 py-3">
        <Link
          href="/"
          className="rounded text-lg font-semibold text-teal-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700"
        >
          NF-e Insights
        </Link>
        <nav aria-label="Principal">
          <ul className="flex gap-1">
            {links.map(({ href, label }) => {
              const active = href === "/" ? pathname === "/" : pathname.startsWith(href);
              return (
                <li key={href}>
                  <Link
                    href={href}
                    aria-current={active ? "page" : undefined}
                    className={`block rounded-md px-3 py-2 text-sm font-medium focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-700 ${
                      active ? "bg-teal-50 text-teal-800" : "text-slate-700 hover:bg-slate-100"
                    }`}
                  >
                    {label}
                  </Link>
                </li>
              );
            })}
          </ul>
        </nav>
      </div>
    </header>
  );
}
