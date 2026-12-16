import React, { useEffect, useRef, useState } from "react";
import { X } from "lucide-react";
import { useApp, today } from "../contexts/Finora";
import { postJson, putJson, command } from "../services/api";

const forms = {
  accounts: ["Nova conta ou carteira", "name opening"],
  transfers: ["Transferência", "fromAccountId toAccountId amount date"],
  categories: ["Categoria", "name color icon kind"],
  cards: ["Cartão", "name limit closingDay dueDay"],
  goals: ["Nova meta", "name amount date"],
  contributions: ["Registrar progresso", "amount date"],
  budgets: ["Orçamento mensal", "categoryId amount"],
  installments: [
    "Compra parcelada",
    "description amount date count cardId accountId categoryId firstDue",
  ],
  recurrences: [
    "Recorrência mensal",
    "description amount date count type accountId categoryId",
  ],
  "series-update": ["Editar série inteira", "description categoryId"],
  INCOME: [
    "Receita",
    "description amount date accountId categoryId method status",
  ],
  EXPENSE: [
    "Despesa",
    "description amount date accountId categoryId method status",
  ],
  "invoice-pay": ["Pagar fatura", "accountId amount"],
};
const titles = {
  name: "Nome",
  description: "Descrição",
  amount: "Valor (R$)",
  opening: "Saldo inicial",
  date: "Data",
  accountId: "Conta",
  fromAccountId: "Origem",
  toAccountId: "Destino",
  cardId: "Cartão",
  categoryId: "Categoria",
  count: "Quantidade de meses",
  firstDue: "Primeiro vencimento sem cartão",
  limit: "Limite",
  closingDay: "Dia de fechamento",
  dueDay: "Dia de vencimento",
  icon: "Ícone",
  color: "Cor",
  kind: "Natureza",
  status: "Situação",
  method: "Forma de pagamento",
  type: "Tipo",
};
const numbers = ["amount", "opening", "count", "limit", "closingDay", "dueDay"];
export default function Editor() {
  const {
    modal: { kind: k, row: r, id },
    data,
    go,
    run,
    busy,
    error,
    open,
    user,
    month,
  } = useApp();
  const dialog = useRef(null),
    [card, setCard] = useState("");
  useEffect(() => {
    dialog.current.showModal();
  }, []);
  const closing = () => openClose();
  const { close: openClose } = useApp();
  const accounts = data.accounts.filter(
    (a) => !a.arquivada || a.id === r.conta_id,
  );
  const opts = {
    fromAccountId: accounts,
    toAccountId: accounts,
    accountId: accounts,
    categoryId: data.categories.filter(
      (c) => !c.arquivada || c.id === r.categoria_id,
    ),
    cardId: [{ id: "", nome: "Sem cartão" }, ...data.cards],
    status: { PAID: "Pago ou recebido", PENDING: "Pendente" },
    type: { EXPENSE: "Despesa", INCOME: "Receita" },
    method: {
      PIX: "Pix",
      DINHEIRO: "Dinheiro",
      DEBITO: "Débito",
      CREDITO: "Crédito avulso",
      BOLETO: "Boleto",
      TRANSFERENCIA: "Transferência",
      OUTRO: "Outro",
    },
    icon: {
      Tag: "Etiqueta",
      Car: "Carro",
      House: "Casa",
      ShoppingBag: "Compras",
      Heart: "Saúde",
    },
    kind: { BOTH: "Ambas", EXPENSE: "Despesa", INCOME: "Receita" },
  };
  const initial = {
    name: r.nome,
    description: r.descricao,
    amount: r.aberto ?? r.valor,
    accountId: r.conta_id,
    categoryId:
      r.categoria_id ??
      (k === "INCOME"
        ? data.categories.find((c) => /^sal[aá]rio/i.test(c.nome))?.id
        : undefined),
    date: r.data || today(),
    method: r.forma_pagamento,
    status: r.pendente ? "PENDING" : "PAID",
    color: r.cor || "#008462",
    icon: r.icone,
    kind: r.natureza,
    opening: 0,
    limit: r.limite,
    dueDay: r.dia_vencimento,
    closingDay: r.dia_fechamento,
  };
  function submit(e) {
    e.preventDefault();
    const v = Object.fromEntries(new FormData(e.currentTarget));
    for (const name in v)
      if (v[name] === "") delete v[name];
      else if (numbers.includes(name) || name.endsWith("Id"))
        v[name] = Number(v[name]);
    if (k === "budgets") v.date = month + "-01";
    if (k === "invoice-pay")
      Object.assign(v, { date: r.vencimento, cardId: r.cartao_id });
    if (r.id) v.id = r.id;
    if (
      ["series-update", "invoice-pay", "recurrences", "installments"].includes(
        k,
      ) &&
      !confirm("Confirmar a operação com os dados informados?")
    )
      return;
    run(() => {
      if (["INCOME", "EXPENSE"].includes(k)) {
        const payload = {
          descricao: v.description,
          valor: v.amount,
          data: v.date,
          usuarioId: user.usuarioId,
          contaId: v.accountId,
          categoriaId: v.categoryId,
          tipo: k === "EXPENSE" ? "SAIDA" : "ENTRADA",
          pendente: v.status === "PENDING",
          formaPagamento: v.method,
        };
        return r.id
          ? putJson("/lancamentos/" + r.id, payload)
          : postJson("/lancamentos", payload);
      }
      const action =
        r.id && k === "categories"
          ? "category-update"
          : r.id && k === "cards"
            ? "card-update"
            : k;
      return command(action, v, id);
    });
  }
  return (
    <dialog ref={dialog} onCancel={closing}>
      <div className="row">
        <h2>{k === "new" ? "Novo lançamento" : forms[k][0]}</h2>
        <button onClick={closing} aria-label="Fechar">
          <X />
        </button>
      </div>
      {k === "new" ? (
        <div className="stack">
          {[
            "INCOME",
            "EXPENSE",
            "transfers",
            "installments",
            "recurrences",
          ].map((x) => (
            <button className="choice" key={x} onClick={() => open(x)}>
              {forms[x][0]}
            </button>
          ))}
          <button onClick={() => go("imports")}>Importar extrato</button>
        </div>
      ) : (
        <form onSubmit={submit}>
          {forms[k][1]
            .split(" ")
            .filter((n) => n !== "firstDue" || !card)
            .map((n) => {
              const list = opts[n];
              return (
                <label key={n}>
                  {k === "goals" && n === "date"
                    ? "Prazo"
                    : k === "installments" && n === "amount"
                      ? "Valor total da compra"
                      : titles[n]}
                  {list ? (
                    <select
                      required={n !== "cardId"}
                      name={n}
                      defaultValue={initial[n]}
                      onChange={
                        n === "cardId"
                          ? (e) => setCard(e.target.value)
                          : undefined
                      }
                    >
                      {(Array.isArray(list)
                        ? list.map((a) => [a.id, a.nome])
                        : Object.entries(list)
                      ).map(([v, t]) => (
                        <option key={v} value={v}>
                          {t}
                        </option>
                      ))}
                    </select>
                  ) : (
                    <input
                      name={n}
                      required={n !== "firstDue"}
                      type={
                        numbers.includes(n)
                          ? "number"
                          : ["date", "firstDue"].includes(n)
                            ? "date"
                            : n === "color"
                              ? "color"
                              : "text"
                      }
                      step={
                        ["amount", "limit", "opening"].includes(n) ? ".01" : 1
                      }
                      min={
                        numbers.includes(n)
                          ? n === "opening"
                            ? 0
                            : ["count", "closingDay", "dueDay"].includes(n)
                              ? 1
                              : 0.01
                          : undefined
                      }
                      max={
                        n === "count"
                          ? 120
                          : ["closingDay", "dueDay"].includes(n)
                            ? 31
                            : undefined
                      }
                      readOnly={k === "invoice-pay" && n === "amount"}
                      defaultValue={initial[n]}
                    />
                  )}
                </label>
              );
            })}
          {card && (
            <p>
              Compras no dia do fechamento entram no ciclo seguinte. As parcelas
              começam pendentes.
            </p>
          )}
          {error && <p role="alert">{error}</p>}
          <button className="primary-button" disabled={busy}>
            Salvar
          </button>
        </form>
      )}
    </dialog>
  );
}
