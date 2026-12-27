import { isCnpj } from "./format";

const KEYS = ["from", "to", "issuer", "uf", "q"] as const;
type Key = (typeof KEYS)[number];

export type Filters = Partial<Record<Key, string>>;

/** Cada tela lê da URL só os filtros que mostra: um filtro invisível deixaria os números sem explicação. */
export const DASHBOARD_FILTERS: readonly Key[] = ["from", "to", "issuer", "uf"];
export const LIST_FILTERS: readonly Key[] = ["q"];

export const MAX_QUERY = 200;

/** Uma data que existe, com ano de quatro dígitos. Durante a digitação o navegador informa 0002-06-01. */
export function isCompleteDate(value: string): boolean {
  if (!/^[1-9]\d{3}-\d\d-\d\d$/.test(value)) return false;
  const date = new Date(`${value}T00:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.toISOString().startsWith(value);
}

const completeDate = (value: string) => (isCompleteDate(value) ? value : "");

/** Sem pontuação, como no banco; "abc" na URL não é o documento de ninguém. */
function cleanDocument(value: string): string {
  const code = value.replace(/[^0-9a-z]/gi, "").toUpperCase();
  return isCnpj(code) ? code : value.replace(/\D/g, "");
}

/** O valor como o campo o mostra, ou vazio se a URL foi editada com algo que nenhum campo mostraria. */
const clean: Record<Key, (value: string) => string> = {
  from: completeDate,
  to: completeDate,
  issuer: cleanDocument,
  uf: (value) => (/^[a-z]{2}$/i.test(value) ? value.toUpperCase() : ""),
  q: (value) => value.slice(0, MAX_QUERY),
};

export function filtersFromSearchParams(params: URLSearchParams, keys: readonly Key[] = KEYS): Filters {
  const filters: Filters = {};
  for (const key of keys) {
    const value = clean[key](params.get(key) ?? "");
    if (value) filters[key] = value;
  }
  return filters;
}

export function filtersToQuery(filters: Filters): string {
  const params = new URLSearchParams();
  for (const key of KEYS) {
    const value = filters[key];
    if (value) params.set(key, value);
  }
  return params.toString();
}

/** Troca a busca da URL na hora e sem ir ao servidor do Next; o useSearchParams das telas acompanha. */
export function replaceQuery(query: string) {
  window.history.replaceState(null, "", query ? `?${query}` : window.location.pathname);
}
