import { describe, expect, it } from "vitest";
import {
  formatAccessKey,
  formatBasisPoints,
  formatCents,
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
  it("CPF", () => expect(formatDocument("12345678901")).toBe("123.456.789-01"));
  it("outro tamanho fica como está", () => expect(formatDocument("123")).toBe("123"));
  it("chave de acesso em grupos de 4", () =>
    expect(formatAccessKey("35260312345678000190550010000001231000001234")).toBe(
      "3526 0312 3456 7800 0190 5500 1000 0001 2310 0000 1234",
    ));
});
