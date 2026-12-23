import { describe, expect, it } from "vitest";
import { validateSelection } from "./upload";

const file = (name: string, size = 10) => {
  const f = new File(["x"], name);
  Object.defineProperty(f, "size", { value: size });
  return f;
};

describe("validateSelection", () => {
  it("aceita xml e zip", () => {
    expect(validateSelection([file("a.xml"), file("b.ZIP")])).toEqual({ ok: true });
  });
  it("rejeita seleção vazia", () => {
    expect(validateSelection([])).toMatchObject({ ok: false });
  });
  it("rejeita extensão inválida citando o arquivo", () => {
    const r = validateSelection([file("a.xml"), file("nota.pdf")]);
    expect(r.ok).toBe(false);
    if (!r.ok) expect(r.message).toContain("nota.pdf");
  });
  it("rejeita mais de 2000 arquivos", () => {
    const files = Array.from({ length: 2001 }, (_, i) => file(`n${i}.xml`));
    const r = validateSelection(files);
    expect(r.ok).toBe(false);
    if (!r.ok) expect(r.message).toContain("no máximo 2.000 arquivos por importação (você escolheu 2.001)");
  });
  it("aceita exatamente 2000", () => {
    const files = Array.from({ length: 2000 }, (_, i) => file(`n${i}.xml`));
    expect(validateSelection(files).ok).toBe(true);
  });
  it("rejeita mais de 50 MB somados", () => {
    const r = validateSelection([file("a.zip", 30 * 1024 * 1024), file("b.zip", 21 * 1024 * 1024)]);
    expect(r.ok).toBe(false);
    if (!r.ok) expect(r.message).toContain("50 MB");
  });
  it("aceita exatamente 50 MB", () => {
    expect(validateSelection([file("a.zip", 50 * 1024 * 1024)]).ok).toBe(true);
  });
});
