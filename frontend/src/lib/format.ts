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

export function formatDocument(doc: string): string {
  const d = doc.replace(/\D/g, "");
  if (d.length === 14) return d.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, "$1.$2.$3/$4-$5");
  if (d.length === 11) return d.replace(/^(\d{3})(\d{3})(\d{3})(\d{2})$/, "$1.$2.$3-$4");
  return doc;
}

export function formatAccessKey(key: string): string {
  return key.replace(/\s/g, "").replace(/(.{4})/g, "$1 ").trim();
}
