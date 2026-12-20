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
});
