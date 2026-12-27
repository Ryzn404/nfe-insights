const currency = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });

/** Centavos inteiros -> "R$ 1.234,56" sem passar por ponto flutuante. */
export function formatCents(cents: number | bigint): string {
  const big = BigInt(cents);
  const negative = big < BigInt(0);
  const abs = negative ? -big : big;
  const text = abs.toString().padStart(3, "0");
  const decimal = `${text.slice(0, -2)}.${text.slice(-2)}`;
  return currency.format(`${negative ? "-" : ""}${decimal}` as unknown as number);
}

const count = new Intl.NumberFormat("pt-BR");

/** 1900 -> "1.900". */
export function formatCount(value: number): string {
  return count.format(value);
}

/** Pontos-base inteiros -> "17,35%". */
export function formatBasisPoints(bp: number): string {
  const negative = bp < 0;
  const abs = Math.abs(Math.trunc(bp));
  const int = Math.floor(abs / 100);
  const frac = String(abs % 100).padStart(2, "0");
  return `${negative ? "-" : ""}${int},${frac}%`;
}

export function formatIsoDate(iso: string): string {
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso);
  return m ? `${m[3]}/${m[2]}/${m[1]}` : iso;
}

const MONTHS = ["jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"];

export function formatMonth(month: string): string {
  const m = /^(\d{4})-(\d{2})$/.exec(month);
  if (!m) return month;
  return `${MONTHS[Number(m[2]) - 1] ?? m[2]}/${m[1]}`;
}

/** Sem pontuação. Desde julho de 2026 as 12 primeiras posições podem ter letras maiúsculas. */
export function isCnpj(doc: string): boolean {
  return /^[0-9A-Z]{12}\d{2}$/.test(doc);
}

/** CNPJ ou CPF com pontuação; outro formato fica como está. */
export function formatDocument(doc: string): string {
  if (isCnpj(doc)) return doc.replace(/^(.{2})(.{3})(.{3})(.{4})(.{2})$/, "$1.$2.$3/$4-$5");
  return doc.replace(/^(\d{3})(\d{3})(\d{3})(\d{2})$/, "$1.$2.$3-$4");
}

export function formatAccessKey(key: string): string {
  return key.replace(/\s/g, "").replace(/(.{4})/g, "$1 ").trim();
}

/**
 * Decimal em texto ("12.5000") -> "12,5", sem passar por ponto flutuante.
 * Apara zeros à direita até `minFraction` casas; não arredonda.
 */
export function formatDecimal(value: string, minFraction = 0): string {
  const m = /^(-?)(\d+)(?:\.(\d+))?$/.exec(value.trim());
  if (!m) return value;
  const [, sign, int, frac = ""] = m;
  let fraction = frac.replace(/0+$/, "");
  if (fraction.length < minFraction) fraction = fraction.padEnd(minFraction, "0");
  const grouped = int.replace(/^0+(?=\d)/, "").replace(/\B(?=(\d{3})+(?!\d))/g, ".");
  return `${sign}${grouped}${fraction ? `,${fraction}` : ""}`;
}

const compactCurrency = new Intl.NumberFormat("pt-BR", {
  style: "currency",
  currency: "BRL",
  notation: "compact",
  maximumFractionDigits: 1,
  minimumFractionDigits: 0,
});

/**
 * Rótulo curto de eixo: centavos -> "R$ 12 mil". Trunca para reais inteiros (só para eixos).
 * Aceita número não inteiro (ticks de eixo) sem lançar.
 */
export function formatCompactCents(cents: number | bigint): string {
  const reais = typeof cents === "bigint" ? Number(cents / BigInt(100)) : Math.trunc(cents / 100);
  return compactCurrency.format(Number.isFinite(reais) ? reais : 0);
}
