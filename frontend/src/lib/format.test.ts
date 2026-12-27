import { describe, expect, it } from "vitest";
import {
  formatAccessKey,
  formatBasisPoints,
  formatCents,
  formatCompactCents,
  formatDecimal,
  formatDocument,
  formatIsoDate,
  formatMonth,
} from "./format";

const norm = (s: string) => s.replace(/\u00a0/g, " ");

describe("formatCents", () => {
  it("formata zero", () => expect(norm(formatCents(0))).toBe("R$ 0,00"));
  it("formata centavos pequenos", () => expect(norm(formatCents(5))).toBe("R$ 0,05"));
  it("formata valores grandes sem perder precisão", () =>
    expect(norm(formatCents(123456789))).toBe("R$ 1.234.567,89"));
  it("formata negativos", () => expect(norm(formatCents(-1050))).toBe("-R$ 10,50"));
});

describe("formatBasisPoints", () => {
  it("1735 vira 17,35%", () => expect(formatBasisPoints(1735)).toBe("17,35%"));
  it("0 vira 0,00%", () => expect(formatBasisPoints(0)).toBe("0,00%"));
});

describe("datas", () => {
  it("formatIsoDate", () => expect(formatIsoDate("2026-03-15")).toBe("15/03/2026"));
  it("formatMonth", () => expect(formatMonth("2026-03")).toBe("mar/2026"));
  it("formatMonth dezembro", () => expect(formatMonth("2026-12")).toBe("dez/2026"));
});

describe("máscaras", () => {
  it("CNPJ", () => expect(formatDocument("12345678000190")).toBe("12.345.678/0001-90"));
  it("CNPJ com letras", () => expect(formatDocument("12ABC34501DE35")).toBe("12.ABC.345/01DE-35"));
  it("CPF", () => expect(formatDocument("12345678901")).toBe("123.456.789-01"));
  it.each(["123", "AB12345678901", "12ABC34501DEXY"])("outro formato fica como está: %s", (doc) =>
    expect(formatDocument(doc)).toBe(doc));
  it("chave de acesso em grupos de 4", () =>
    expect(formatAccessKey("35260312345678000190550010000001231000001234")).toBe(
      "3526 0312 3456 7800 0190 5500 1000 0001 2310 0000 1234",
    ));
});

describe("formatDecimal", () => {
  it("troca ponto por vírgula e apara zeros até o mínimo", () => {
    expect(formatDecimal("12.5000", 0)).toBe("12,5");
    expect(formatDecimal("3.1234567890", 2)).toBe("3,123456789");
    expect(formatDecimal("10.0000000000", 2)).toBe("10,00");
    expect(formatDecimal("2", 2)).toBe("2,00");
  });
  it("agrupa milhares sem perder precisão em números grandes", () => {
    expect(formatDecimal("12345678901234567890.1200", 2)).toBe("12.345.678.901.234.567.890,12");
  });
  it("devolve o texto original se não for decimal", () => {
    expect(formatDecimal("abc", 2)).toBe("abc");
  });
});

describe("formatCompactCents", () => {
  it("abrevia valores grandes em reais inteiros", () => {
    expect(norm(formatCompactCents(0))).toBe("R$ 0");
    expect(norm(formatCompactCents(1234500))).toBe("R$ 12,3 mil");
    expect(norm(formatCompactCents(250000000))).toBe("R$ 2,5 mi");
  });

  it("não lança com número fracionário (tick de eixo com poucos centavos)", () => {
    expect(() => formatCompactCents(0.25)).not.toThrow();
    expect(norm(formatCompactCents(0.25))).toBe("R$ 0");
    expect(norm(formatCompactCents(150.5))).toBe("R$ 1");
    expect(norm(formatCompactCents(Number.NaN))).toBe("R$ 0");
  });
});
