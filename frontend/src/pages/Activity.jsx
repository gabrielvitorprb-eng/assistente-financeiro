import React, { useState, useEffect } from "react";
import {
  ChevronLeft,
  ChevronRight,
  ShieldCheck,
  Activity as Pulse,
} from "lucide-react";
import { useApp, label, date } from "../contexts/Finora";
import { getJson, postJson, command } from "../services/api";
import Password from "../components/Password";
import { warning } from "../utils/import";

const modes = {
  MANUAL: ["Manual", "Revise cada alteração antes de gravar."],
  SMART: [
    "Inteligente",
    "Aprove lotes, faturas, séries e exclusões. Transferências acima de R$ 1.000 também pedem confirmação.",
  ],
  AUTO: [
    "Autônomo",
    "Inclui importações, faturas e séries automáticas. Exclusões continuam sujeitas à aprovação.",
  ],
};
export function Autonomy() {
  const {
    data: { preferences: p },
    run,
    busy,
  } = useApp();
  const [mode, set] = useState(p.autonomia);
  const raise =
    !p.muse_ativo ||
    Object.keys(modes).indexOf(mode) > Object.keys(modes).indexOf(p.autonomia);
  function change(e) {
    e.preventDefault();
    const form = new FormData(e.currentTarget);
    run(
      () =>
        postJson("/security/muse", {
          mode,
          enabled: true,
          consent: form.has("consent"),
          password: form.get("password"),
        }),
      "Preferências atualizadas",
    );
  }
  return (
    <form className="panel autonomy" onSubmit={change}>
      <div className="row">
        <ShieldCheck />
        <strong>Autonomia do Muse</strong>
        <span className="pill">
          {p.muse_ativo ? modes[p.autonomia][0] : "Desativado"}
        </span>
      </div>
      <div className="mode-grid">
        {Object.entries(modes).map(([k, [title, desc]]) => (
          <button
            type="button"
            key={k}
            aria-pressed={mode === k}
            onClick={() => set(k)}
          >
            <b>{title}</b>
            <small>{desc}</small>
          </button>
        ))}
      </div>
      <small>
        O modo vale para todas as chaves ativas, dentro das permissões de cada
        uma. Pedidos anteriores não serão executados. As operações alteram
        apenas os registros do Finora.
      </small>
      {raise && (
        <>
          <label className="permission">
            <input type="checkbox" required name="consent" />
            Autorizo o modo {modes[mode][0]} e o compartilhamento dos dados
            permitidos com o Muse e a Meta.
          </label>
          <label>
            Senha atual
            <Password
              name="password"
              label="Senha atual"
              required
              autoComplete="current-password"
            />
          </label>
        </>
      )}
      <div className="actions">
        {(mode !== p.autonomia || !p.muse_ativo) && (
          <button className="primary-button" disabled={busy}>
            Salvar autonomia
          </button>
        )}
        {p.muse_ativo && (
          <button
            type="button"
            disabled={busy}
            onClick={() =>
              confirm(
                "Desativar o Muse e revogar todas as chaves? Será necessário gerar novas chaves para reconectar.",
              ) &&
              run(() =>
                postJson("/security/muse", { mode: "MANUAL", enabled: false }),
              )
            }
          >
            Desativar e revogar chaves
          </button>
        )}
      </div>
    </form>
  );
}
const titles = {
  imports: "Importação de extrato",
  entry: "Lançamento",
  patch: "Correção de lançamento",
  delete: "Exclusão de lançamento",
  accounts: "Conta",
  categories: "Categoria",
  "category-update": "Edição de categoria",
  cards: "Cartão",
  "card-update": "Edição de cartão",
  installments: "Compra parcelada",
  "series-update": "Alteração da série",
  "invoice-pay": "Pagamento de fatura",
  transfers: "Transferência",
  recurrences: "Recorrência",
  goals: "Meta",
  "goal-update": "Alteração de meta",
  contributions: "Aporte",
  budgets: "Orçamento",
};
const reasons = {
  CHECK_TRANSFER: "Possível transferência própria",
  CHECK_INSTALLMENT: "Confira a parcela",
  DUPLICATE: "Já importado",
  POSSIBLE_DUPLICATE: "Possível duplicidade",
  REFERENCE_CONFLICT: "Referência com valores divergentes",
  CHECK_account: "Confira a conta",
  CHECK_category: "Confira a categoria",
};
function Pager({ page, set, total, size }) {
  if (total <= size) return null;
  return (
    <div className="actions pager">
      <button
        type="button"
        disabled={!page}
        aria-label="Anterior"
        onClick={() => set(page - 1)}
      >
        <ChevronLeft />
      </button>
      {page + 1} de {Math.ceil(total / size)}
      <button
        type="button"
        disabled={(page + 1) * size >= total}
        aria-label="Próxima"
        onClick={() => set(page + 1)}
      >
        <ChevronRight />
      </button>
    </div>
  );
}
function Details({ value }) {
  const { money, data: d } = useApp();
  const names = {
    accountId: "Conta",
    fromAccountId: "Origem",
    toAccountId: "Destino",
    categoryId: "Categoria",
    cardId: "Cartão",
    count: "Quantidade",
    amount: "Valor",
    date: "Data",
    description: "Descrição",
    status: "Estado",
    type: "Tipo",
    name: "Nome",
    id: "Registro",
    closingDay: "Fechamento",
    dueDay: "Vencimento",
    limit: "Limite",
    opening: "Saldo inicial",
    pendente: "Pendente",
    conta_id: "Conta",
    categoria_id: "Categoria",
    valor: "Valor",
    data: "Data",
    descricao: "Descrição",
    firstDue: "Primeiro vencimento",
    color: "Cor",
    kind: "Natureza",
    icon: "Ícone",
    alvo: "Meta",
    nome: "Nome",
    limite: "Limite",
    prazo: "Prazo",
    dia_fechamento: "Fechamento",
    dia_vencimento: "Vencimento",
    cor: "Cor",
    icone: "Ícone",
    natureza: "Natureza",
    total: "Total",
    mes: "Mês",
  };
  function display(k, v) {
    if (["accountId", "conta_id", "fromAccountId", "toAccountId"].includes(k))
      return label(d.accounts, v);
    if (["categoryId", "categoria_id"].includes(k))
      return label(d.categories, v);
    if (k === "cardId") return label(d.cards, v);
    if (
      [
        "amount",
        "valor",
        "total",
        "limit",
        "limite",
        "opening",
        "alvo",
      ].includes(k)
    )
      return money(v);
    if (["data", "date", "firstDue", "prazo", "mes"].includes(k))
      return date(String(v));
    const words = {
      true: "Sim",
      false: "Não",
      INCOME: "Receita",
      EXPENSE: "Despesa",
      PENDING: "Pendente",
      PAID: "Pago",
    };
    return Object.hasOwn(words, String(v)) ? words[String(v)] : String(v);
  }
  return (
    <div>
      {[value].flat().map((item, i) => (
        <div className="facts" key={i}>
          {Object.entries({ ...item, ...item?.changes })
            .filter(([k, v]) => Object.hasOwn(names, k) && v != null)
            .map(([k, v]) => (
              <div key={k}>
                <small>{names[k]}</small>
                {display(k, v)}
              </div>
            ))}
        </div>
      ))}
    </div>
  );
}
function Batch({ row }) {
  const { data: d, money, run, busy } = useApp();
  const original = JSON.parse(row.dados),
    body = row.revisao ? JSON.parse(row.revisao) : original;
  const report = JSON.parse(row.resultado || "null");
  const pending = row.estado === "Pendente",
    batch = row.acao === "imports";
  const [page, setPage] = useState(0),
    [term, search] = useState("");
  const [items, edit] = useState(() =>
    (batch && Array.isArray(body.items) ? body.items : []).map((r, i) => ({
      ...r,
      index: i,
      selected: true,
    })),
  );
  const selected = items.filter((r) => r.selected);
  const filtered = items.filter((r) =>
    String(r.description).toLowerCase().includes(term.toLowerCase()),
  );
  const total = (type) =>
    selected.reduce(
      (sum, r) =>
        sum + (r.type === type ? Math.round(Number(r.amount || 0) * 100) : 0),
      0,
    ) / 100;
  const income = total("INCOME"),
    expense = total("EXPENSE");
  const dates = selected
    .map((r) => r.date)
    .filter((x) => typeof x === "string")
    .sort();
  const accounts = [
    ...new Set(
      selected.map((r) =>
        label(d.accounts, r.accountId) === "—"
          ? String(r.accountName || "A conferir")
          : label(d.accounts, r.accountId),
      ),
    ),
  ];
  const update = (index, patch) =>
    edit((old) => old.map((r, i) => (i === index ? { ...r, ...patch } : r)));
  const flags = items.map(
    (r, i) =>
      report?.issues?.find((x) => x.line === i + 1)?.reason ||
      (pending && typeof r.description === "string"
        ? warning(r, d.transactions)
        : ""),
  );
  function decide(ok) {
    const changes = { id: row.id };
    if (ok && batch)
      changes.items = selected.map(({ selected, index, ...r }) => r);
    if (
      confirm(
        (ok ? "Aprovar" : "Rejeitar") +
          " solicitação #" +
          row.id +
          (ok && batch
            ? " com " +
              selected.length +
              " registros e descartar " +
              (items.length - selected.length) +
              "?"
            : "?"),
      )
    )
      run(
        () => command(ok ? "approve" : "reject", changes),
        ok
          ? "Decisão registrada. Confira o resultado no histórico."
          : "Pedido rejeitado",
      );
  }
  return (
    <details className="movement" open={pending}>
      <summary>
        <span className="pill">{row.estado}</span>{" "}
        <strong>
          #{row.id} · {titles[row.acao] || row.acao}
        </strong>
        <small>
          {new Date(row.instante).toLocaleString("pt-BR")} ·{" "}
          {row.automatica ? "Automático" : row.canal}
          {batch ? " · " + items.length + " movimentos" : ""}
        </small>
      </summary>
      {batch ? (
        <>
          <div className="facts">
            <div>
              <small>Receitas previstas</small>
              {money(income)}
            </div>
            <div>
              <small>Despesas previstas</small>
              {money(expense)}
            </div>
            <div>
              <small>
                {report ? "Impacto registrado" : "Impacto previsto"}
              </small>
              <b>
                {money(
                  report?.impact ??
                    selected.reduce(
                      (n, r) =>
                        n +
                        (r.status === "PENDING"
                          ? 0
                          : (r.type === "INCOME" ? 1 : -1) *
                            Math.round((r.amount || 0) * 100)),
                      0,
                    ) / 100,
                )}
              </b>
            </div>
          </div>
          <p>
            {accounts.join(", ")} · {date(dates[0])} a {date(dates.at(-1))}
          </p>
          {report && (
            <p role="status">
              {report.count} importados · {report.ignored} ignorados ·{" "}
              {report.inconsistent} inconsistentes
            </p>
          )}
          {row.revisao && (
            <details>
              <summary>
                Antes da revisão · {original.items.length} linhas recebidas
              </summary>
              {original.items.map((r, i) => (
                <Details key={i} value={r} />
              ))}
            </details>
          )}
          {flags.some(Boolean) && (
            <p className="attention">
              {flags.filter(Boolean).length} linhas sinalizadas. Confira
              possíveis duplicidades e transferências.
            </p>
          )}
          <input
            aria-label="Pesquisar no lote"
            placeholder="Buscar movimentação"
            value={term}
            onChange={(e) => {
              search(e.target.value);
              setPage(0);
            }}
          />
          {pending && (
            <div className="actions">
              {[true, false].map((selected) => (
                <button
                  key={String(selected)}
                  onClick={() => edit(items.map((r) => ({ ...r, selected })))}
                >
                  {selected ? "Selecionar todas" : "Limpar seleção"}
                </button>
              ))}
            </div>
          )}
          {filtered.slice(page * 8, page * 8 + 8).map((r) => {
            const i = r.index;
            return (
              <div className="review-row" key={i}>
                <div className="row">
                  {pending && (
                    <input
                      type="checkbox"
                      aria-label={"Incluir linha " + (i + 1)}
                      checked={r.selected}
                      onChange={(e) =>
                        update(i, { selected: e.target.checked })
                      }
                    />
                  )}
                  <div>
                    <strong>{String(r.description || "Sem descrição")}</strong>
                    <small>
                      #{i + 1} · {date(String(r.date || ""))} ·{" "}
                      {r.accountId
                        ? label(d.accounts, r.accountId)
                        : String(r.accountName || "Sem conta")}{" "}
                      ·{" "}
                      {r.categoryId
                        ? label(d.categories, r.categoryId)
                        : String(r.categoryName || "Sem categoria")}{" "}
                      · {r.status === "PENDING" ? "Pendente" : "Extrato"} ·{" "}
                      {String(r.source || "Muse")}
                    </small>
                  </div>
                  <b>
                    {r.type === "EXPENSE" ? "−" : "+"}
                    {money(r.amount)}
                  </b>
                </div>
                {flags[i] && (
                  <small className="attention">
                    {reasons[flags[i]] ||
                      (String(flags[i]).includes("_")
                        ? "Dados inconsistentes"
                        : flags[i])}
                  </small>
                )}
                {pending && (
                  <details>
                    <summary>Corrigir linha {i + 1}</summary>
                    <div className="mode-grid">
                      {[
                        ["description", "Descrição", "text"],
                        ["amount", "Valor", "number"],
                        ["date", "Data", "date"],
                      ].map(([k, title, type]) => (
                        <label key={k}>
                          {title}
                          <input
                            type={type}
                            step={type === "number" ? "0.01" : undefined}
                            value={String(r[k] ?? "")}
                            onChange={(e) =>
                              update(i, {
                                [k]:
                                  type === "number"
                                    ? Number(e.target.value)
                                    : e.target.value,
                              })
                            }
                          />
                        </label>
                      ))}
                      {[
                        ["accountId", "Conta", d.accounts],
                        ["categoryId", "Categoria", d.categories],
                      ].map(([k, title, list]) => (
                        <label key={k}>
                          {title}
                          <select
                            value={r[k] || ""}
                            onChange={(e) =>
                              update(i, {
                                [k]: Number(e.target.value),
                                [k.replace("Id", "Name")]: undefined,
                              })
                            }
                          >
                            <option value="" disabled>
                              Selecionar
                            </option>
                            {list.map((o) => (
                              <option key={o.id} value={o.id}>
                                {o.nome}
                              </option>
                            ))}
                          </select>
                        </label>
                      ))}
                      <label>
                        Tipo
                        <select
                          value={r.type}
                          onChange={(e) => update(i, { type: e.target.value })}
                        >
                          <option value="INCOME">Receita</option>
                          <option value="EXPENSE">Despesa</option>
                        </select>
                      </label>
                      <label>
                        Situação
                        <select
                          value={r.status || "PAID"}
                          onChange={(e) =>
                            update(i, { status: e.target.value })
                          }
                        >
                          <option value="PAID">Pago</option>
                          <option value="PENDING">Pendente</option>
                        </select>
                      </label>
                    </div>
                  </details>
                )}
              </div>
            );
          })}
          <Pager page={page} set={setPage} total={filtered.length} size={8} />
          {report?.count > 0 && !row.desfeita && row.estado !== "Desfeita" && (
            <details>
              <summary>Desfazer importação</summary>
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  const password = new FormData(e.currentTarget).get(
                    "password",
                  );
                  if (
                    confirm(
                      "Retirar os " +
                        report.count +
                        " lançamentos do lote #" +
                        row.id +
                        "?",
                    )
                  )
                    run(
                      () =>
                        postJson("/security/undo", {
                          password,
                          batchId: row.id,
                        }),
                      "Importação desfeita",
                    );
                }}
              >
                <p>
                  Se houver alterações posteriores, o lote inteiro será
                  preservado.
                </p>
                <label>
                  Senha atual
                  <Password
                    label="Senha atual"
                    name="password"
                    required
                    autoComplete="current-password"
                  />
                </label>
                <button disabled={busy}>Desfazer lote #{row.id}</button>
              </form>
            </details>
          )}
        </>
      ) : (
        <>
          <Details value={body} />
          {row.anterior && (
            <>
              <b>Antes</b>
              <Details value={JSON.parse(row.anterior)} />
            </>
          )}
          {row.posterior && (
            <>
              <b>Depois</b>
              <Details value={JSON.parse(row.posterior)} />
            </>
          )}
        </>
      )}
      {pending && (
        <div className="actions">
          <button
            className="primary-button"
            disabled={busy || (batch && !selected.length)}
            onClick={() => decide(true)}
          >
            Aprovar{batch ? " " + selected.length : ""}
          </button>
          <button disabled={busy} onClick={() => decide(false)}>
            Rejeitar
          </button>
        </div>
      )}
    </details>
  );
}
export function Activity() {
  const { data } = useApp();
  const [page, set] = useState(0),
    [term, search] = useState(""),
    [status, filter] = useState(""),
    [rows, show] = useState(null);
  useEffect(() => {
    let valid = true;
    show(null);
    const t = setTimeout(
      () =>
        getJson(
          "/finora/activity?" + new URLSearchParams({ page, term, status }),
        )
          .then((r) => {
            if (valid) show(r);
          })
          .catch(() => {
            if (valid) show(false);
          }),
      180,
    );
    return () => {
      valid = false;
      clearTimeout(t);
    };
  }, [page, term, status, data]);
  return (
    <section className="panel activity">
      <div className="row">
        <Pulse />
        <strong>Solicitações e atividades</strong>
        <span className="pill">
          {data.requests.length}{" "}
          {data.requests.length === 1 ? "pendente" : "pendentes"}
        </span>
      </div>
      <div className="filters">
        <input
          type="search"
          aria-label="Pesquisar solicitações"
          placeholder="Número ou descrição"
          value={term}
          onChange={(e) => {
            set(0);
            search(e.target.value);
          }}
        />
        <select
          aria-label="Filtrar situação"
          value={status}
          onChange={(e) => {
            set(0);
            filter(e.target.value);
          }}
        >
          <option value="">Todas as situações</option>
          {[
            "Pendente",
            "Concluída",
            "Revisar",
            "Rejeitada",
            "Expirada",
            "Desfeita",
          ].map((s) => (
            <option key={s}>{s}</option>
          ))}
        </select>
      </div>
      {rows === null ? (
        <p>Buscando atividades…</p>
      ) : rows === false ? (
        <p role="alert">Falha ao consultar. Atualize a página.</p>
      ) : rows.length ? (
        rows.map((r) => <Batch key={r.id + "-" + r.estado} row={r} />)
      ) : (
        <p>Nenhuma atividade encontrada.</p>
      )}
      {rows?.length > 0 ? (
        <Pager
          page={page}
          set={set}
          total={Number(rows[0].quantidade)}
          size={8}
        />
      ) : (
        page > 0 && <button onClick={() => set(0)}>Voltar ao início</button>
      )}
    </section>
  );
}
