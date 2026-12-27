import { describe, expect, it } from "vitest";
import { filtersFromSearchParams, filtersToQuery } from "./filters";

describe("filtros na URL", () => {
  it("ida e volta", () => {
    const f = { from: "2026-01-01", to: "2026-03-31", issuer: "123", uf: "SP", q: "café" };
    const q = filtersToQuery(f);
    expect(filtersFromSearchParams(new URLSearchParams(q))).toEqual(f);
  });
  it("omite chaves vazias", () => {
    expect(filtersToQuery({ from: "", uf: "SP", q: undefined })).toBe("uf=SP");
  });
  it("ordem estável", () => {
    expect(filtersToQuery({ q: "x", uf: "SP", from: "2026-01-01" })).toBe(
      "from=2026-01-01&uf=SP&q=x",
    );
  });
  it("ignora parâmetros desconhecidos", () => {
    expect(filtersFromSearchParams(new URLSearchParams("job=1&uf=RJ"))).toEqual({ uf: "RJ" });
  });

  it("descarta da URL o que nenhum campo consegue mostrar", () => {
    const parse = (query: string) => filtersFromSearchParams(new URLSearchParams(query));
    expect(parse("from=abc&to=2026-02-30&uf=São Paulo&issuer=abc")).toEqual({});
    expect(parse("from=20266-01-01&to=0002-06-01")).toEqual({});
    expect(parse("uf=sp&issuer=11.222.333/0001-81")).toEqual({ uf: "SP", issuer: "11222333000181" });
  });
  it("aceita CNPJ com letras, com ou sem pontuação", () => {
    const issuer = (value: string) => filtersFromSearchParams(new URLSearchParams({ issuer: value })).issuer;
    expect(issuer("12ABC34501DE35")).toBe("12ABC34501DE35");
    expect(issuer("12.abc.345/01de-35")).toBe("12ABC34501DE35");
    expect(issuer("naoexiste")).toBeUndefined();
  });
  it("corta uma busca que não caberia no endereço da chamada", () => {
    expect(filtersFromSearchParams(new URLSearchParams({ q: "a".repeat(5000) })).q).toHaveLength(200);
  });
});
