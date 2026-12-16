import test from "node:test";
import assert from "node:assert/strict";
import { parseStatement, warning } from "./import.js";
test("CSV brasileiro e sinal", () => {
  const [r] = parseStatement(
    "Data;Descrição;Valor\n22/12/2026;Oficina;-1.230,50",
  );
  assert.equal(r.amount, 1230.5);
  assert.equal(r.type, "EXPENSE");
  assert.equal(
    warning({ ...r, accountId: 2 }, [
      { conta_id: 2, data: r.date, descricao: "oficina", valor: r.amount },
    ]),
    "Possível duplicidade",
  );
});
test("OFX SGML e identificador", () => {
  const [r] = parseStatement(
    "<STMTTRN><DTPOSTED>20260101<TRNAMT>12.90<FITID>abc<NAME>A</STMTTRN>",
  );
  assert.equal(r.reference, "abc");
  assert.equal(r.date, "2026-01-01");
  assert.equal(r.type, "INCOME");
});
