import Papa from "papaparse";

function clean(value) {
  return String(value ?? "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim();
}
function item(date, value, description, reference, source) {
  const iso = date?.trim().replace(/^(\d\d)\/(\d\d)\/(\d{4})$/, "$3-$2-$1");
  let number = String(value).replace(/R\$|\s/g, "");
  if (number.includes(","))
    number = number.replaceAll(".", "").replace(",", ".");
  if (
    !/^-?\d+(\.\d{1,2})?$/.test(number) ||
    !Number(number) ||
    !description?.trim() ||
    !/^\d{4}-\d\d-\d\d$/.test(iso) ||
    new Date(iso).toISOString().slice(0, 10) !== iso
  )
    throw Error("Confira as datas, descrições e valores do extrato.");
  return {
    date: iso,
    amount: Math.abs(Number(number)),
    type: Number(number) < 0 ? "EXPENSE" : "INCOME",
    description: description.trim(),
    source,
    reference: reference?.trim() || undefined,
  };
}
export function parseStatement(text) {
  if (/<STMTTRN>/i.test(text)) {
    return text
      .split(/<STMTTRN>/i)
      .slice(1)
      .map((block) => {
        const get = (name) =>
          block
            .split(/<\/STMTTRN>/i)[0]
            .match(new RegExp("<" + name + ">([^<\\r\\n]+)", "i"))?.[1]
            .trim();
        const date = get("DTPOSTED")
          ?.slice(0, 8)
          .replace(/(....)(..)(..)/, "$1-$2-$3");
        return item(
          date,
          get("TRNAMT"),
          get("MEMO") || get("NAME"),
          get("FITID"),
          "OFX",
        );
      });
  }
  const result = Papa.parse(text, {
    header: true,
    skipEmptyLines: "greedy",
    transformHeader: clean,
  });
  if (result.errors.length || !result.data.length)
    throw Error("CSV inválido. Use data, descrição, valor e ID opcional.");
  return result.data.map((r) =>
    item(
      r.data || r.date,
      r.valor || r.amount,
      r.descricao || r.description || r.historico,
      r.id || r.fitid,
      "CSV",
    ),
  );
}
export function warning(row, history) {
  if (
    history.some(
      (t) =>
        t.conta_id === row.accountId &&
        row.reference &&
        row.reference === t.banco_ref &&
        t.origem === row.source,
    )
  )
    return "ID já importado";
  const matches = history.filter(
    (t) => t.data === row.date && t.valor === row.amount,
  );
  if (
    matches.some(
      (t) =>
        t.conta_id === row.accountId &&
        clean(t.descricao) === clean(row.description),
    )
  )
    return "Possível duplicidade";
  if (
    matches.some(
      (t) =>
        t.conta_id !== row.accountId &&
        (t.tipo === "SAIDA") !== (row.type === "EXPENSE"),
    )
  )
    return "Possível transferência";
  return "";
}
