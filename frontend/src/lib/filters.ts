export type Filters = {
  from?: string;
  to?: string;
  issuer?: string;
  uf?: string;
  q?: string;
};

const KEYS = ["from", "to", "issuer", "uf", "q"] as const;

export function filtersFromSearchParams(params: URLSearchParams): Filters {
  const filters: Filters = {};
  for (const key of KEYS) {
    const value = params.get(key);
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
