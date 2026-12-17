import { Activity, Autonomy } from "./Activity";
import React, { useState } from "react";
import {
  ArrowUpRight,
  ArrowDownLeft,
  ArrowLeftRight,
  Plus,
  Pencil,
  Trash2,
  Download,
  Wallet,
  Tag,
  Car,
  ShoppingBag,
  House,
  Heart,
  ChevronRight,
} from "lucide-react";
import { useApp, label, sum, net, date, today } from "../contexts/Finora";
import { parseStatement, warning } from "../utils/import";
import { MuseKeys } from "../Settings";
import * as api from "../services/api";
const Ring = React.lazy(() =>
  import("./Reports").then(({ Ring }) => ({ default: Ring })),
);

const Empty = ({ children }) => (
  <div className="empty">
    <Wallet />
    {children || "Nenhum registro neste período."}
  </div>
);
function Entries({ rows, select, selected = [] }) {
  const { data: d, open, run, money } = useApp();
  if (!rows.length) return <Empty />;
  return rows.map((t) => {
    const income = t.tipo === "ENTRADA";
    const cat = d.categories.find((c) => c.id === t.categoria_id);
    const Icon = { Car, ShoppingBag, House, Heart }[cat?.icone] || Tag;
    return (
      <article className="entry" key={t.id}>
        {select && (
          <input
            aria-label={"Selecionar " + t.descricao}
            type="checkbox"
            checked={selected.includes(t.id)}
            onChange={() => select(t.id)}
          />
        )}
        <i style={{ color: cat?.cor }}>
          <Icon />
        </i>
        <button
          className="grow"
          onClick={() => open(income ? "INCOME" : "EXPENSE", t)}
        >
          <strong>
            {t.descricao} {t.serie_id && t.numero + "/" + t.parcelas}
          </strong>
          <small>
            {date(t.data)} · {cat?.nome} · {label(d.accounts, t.conta_id)}{" "}
            {t.cartao_id && " · " + label(d.cards, t.cartao_id)}
          </small>
        </button>
        <div className={"price " + (income ? "positive" : "")}>
          {income ? "+" : "−"} {money(t.valor)}
          <small>
            {t.pendente ? (t.data < today() ? "Vencido" : "Pendente") : "Pago"}
          </small>
        </div>
        {select && (
          <div className="actions">
            {t.serie_id && (
              <button
                title="Editar série"
                onClick={() => open("series-update", { ...t, id: t.serie_id })}
              >
                <Pencil />
              </button>
            )}
            <button
              title="Excluir"
              onClick={() =>
                confirm("Excluir este lançamento?") &&
                run(() => api.deleteJson("/lancamentos/" + t.id))
              }
            >
              <Trash2 />
            </button>
          </div>
        )}
      </article>
    );
  });
}
export function Dashboard() {
  const { data: d, money, go, period, open, month } = useApp();
  const pending = d.transactions.filter((t) => t.pendente).reverse();
  const due = pending.filter((t) => t.tipo === "SAIDA");
  const paid = period.filter((t) => !t.pendente);
  const active = d.keys.filter((k) => !k.revokedAt);
  const total = d.balance.total;
  return (
    <>
      {(d.requests.length > 0 || d.issues > 0) && (
        <button className="panel notice-muse" onClick={() => go("muse")}>
          Muse · {d.requests.length}{" "}
          {d.requests.length === 1 ? "pendente" : "pendentes"} · {d.issues}{" "}
          {d.issues === 1 ? "lote" : "lotes"} para revisar nas últimas 24 h{" "}
          <ChevronRight />
        </button>
      )}
      <section className="hero">
        <div className="arcs" />
        <button className="balance" onClick={() => go("accounts")}>
          Saldo disponível <ChevronRight />
          <strong>{money(total)}</strong>
        </button>
        <div className="split">
          <button onClick={() => go("ledger")}>
            Saldo mensal · realizado<b>{money(net(paid))}</b>
          </button>
          <button onClick={() => go("calendar")}>
            Projeção até o fim do mês
            <b>
              {money(
                total + net(pending.filter((t) => t.data.slice(0, 7) <= month)),
              )}
            </b>
          </button>
        </div>
        <div className="actions">
          {[
            ["INCOME", "Receita", ArrowDownLeft],
            ["EXPENSE", "Despesa", ArrowUpRight],
            ["transfers", "Transferir", ArrowLeftRight],
          ].map(([k, n, I]) => (
            <button key={k} onClick={() => open(k)}>
              <I />
              {n}
            </button>
          ))}
        </div>
      </section>
      <section className="metrics">
        {[
          [
            "Receitas",
            sum(period.filter((t) => t.tipo === "ENTRADA")),
            "ledger",
            { tipo: "ENTRADA" },
          ],
          [
            "Despesas",
            sum(period.filter((t) => t.tipo === "SAIDA")),
            "ledger",
            { tipo: "SAIDA" },
          ],
          ["A pagar", sum(due), "calendar"],
          ["Patrimônio em contas", total, "accounts"],
        ].map(([name, value, key, f]) => (
          <button key={name} className="panel" onClick={() => go(key, f)}>
            {name}
            <b>{money(value)}</b>
          </button>
        ))}
      </section>
      <div className="grid">
        <div className="panel">
          <div className="row">
            <h2>Últimos lançamentos</h2>
            <button onClick={() => go("ledger")}>Ver todos</button>
          </div>
          <Entries rows={period.slice(0, 5)} />
        </div>
        <React.Suspense fallback={<p role="status">Carregando gráfico…</p>}>
          <Ring rows={period} />
        </React.Suspense>
        <div className="panel">
          <h2>Próximos vencimentos</h2>
          <Entries rows={due.slice(0, 4)} />
        </div>
        <div className="panel">
          <h2>Planejamento</h2>
          {[
            [
              "invoices",
              "Faturas em aberto",
              money(d.invoices.reduce((n, r) => n + r.aberto, 0)),
            ],
            ["goals", "Metas", d.goals.length + " cadastradas"],
            [
              "budgets",
              "Orçamento mensal",
              money(sum(d.budgets.filter((b) => b.mes.startsWith(month)))),
            ],
            [
              "muse",
              "Muse",
              active.some((k) => k.lastUsedAt)
                ? "Uso registrado"
                : active.length
                  ? "Chave sem uso"
                  : "Inativo",
            ],
          ].map(([key, n, v]) => (
            <button key={key} className="row choice" onClick={() => go(key)}>
              {n}
              <b>{v}</b>
            </button>
          ))}
          <Progress />
        </div>
      </div>
    </>
  );
}
export function Ledger() {
  const { period, filter, data: d, run, open, tell } = useApp();
  const [f, set] = useState(filter),
    [selected, pick] = useState([]);
  const rows = (f.all ? d.transactions : period).filter(
    (t) =>
      (!f.q || t.descricao.toLowerCase().includes(f.q.toLowerCase())) &&
      (!f.min || t.valor >= Number(f.min)) &&
      (!f.max || t.valor <= Number(f.max)) &&
      ["tipo", "categoria_id", "conta_id", "cartao_id", "pendente"].every(
        (k) => !f[k] || String(f[k]) === String(t[k]),
      ),
  );
  const active = rows.map((t) => t.id).filter((id) => selected.includes(id));
  const field = (k) => ({
    value: f[k] || "",
    onChange: (e) => set({ ...f, [k]: e.target.value }),
  });
  function exportRows() {
    const a = document.createElement("a");
    a.href = URL.createObjectURL(
      new Blob([JSON.stringify(rows, null, 2)], { type: "application/json" }),
    );
    a.download = "extrato.json";
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 5000);
  }
  return (
    <section className="panel">
      <div className="row">
        <h2>{rows.length} lançamentos</h2>
        <div className="actions">
          <button onClick={exportRows} title="Exportar">
            <Download />
          </button>
          <button onClick={() => open("new")}>
            <Plus />
            Novo
          </button>
        </div>
      </div>
      <div className="filters">
        <input
          aria-label="Buscar"
          placeholder="Buscar descrição"
          {...field("q")}
        />
        {[
          ["tipo", "Tipo", { ENTRADA: "Receitas", SAIDA: "Despesas" }],
          ["categoria_id", "Categoria", d.categories],
          ["conta_id", "Conta", d.accounts],
          ["cartao_id", "Cartão", d.cards],
          ["pendente", "Situação", { true: "Pendentes", false: "Pagos" }],
        ].map(([k, n, opts]) => (
          <select key={k} aria-label={n} {...field(k)}>
            <option value="">{n}</option>
            {(Array.isArray(opts)
              ? opts.map((o) => [o.id, o.nome])
              : Object.entries(opts)
            ).map(([id, name]) => (
              <option key={id} value={id}>
                {name}
              </option>
            ))}
          </select>
        ))}
        {["min", "max"].map((k) => (
          <input
            key={k}
            type="number"
            placeholder={k === "min" ? "Valor mínimo" : "Valor máximo"}
            {...field(k)}
          />
        ))}
        <button
          aria-pressed={!!f.all}
          onClick={() => set({ ...f, all: !f.all })}
        >
          Todas as datas
        </button>
      </div>
      {!!active.length && (
        <div className="actions">
          {[true, false].map((p) => (
            <button
              key={String(p)}
              onClick={() =>
                confirm("Alterar " + active.length + " registros?") &&
                run(async () => {
                  await api.command("batch", { ids: active, pending: p });
                  pick([]);
                })
              }
            >
              {p ? "Marcar pendentes" : "Marcar pagos"}
            </button>
          ))}
        </div>
      )}
      <Entries
        rows={rows}
        selected={selected}
        select={(id) =>
          pick(
            selected.includes(id)
              ? selected.filter((i) => i !== id)
              : [...selected, id],
          )
        }
      />
      <details>
        <summary>Histórico de operações</summary>
        <History rows={d.audit} />
      </details>
    </section>
  );
}
function Progress() {
  const { data: d, money, page, period, month, open } = useApp();
  return (
    <>
      {page !== "budgets" &&
        d.goals.map((g) => (
          <article key={g.id}>
            <div className="row">
              <b>
                {g.nome} · {date(g.prazo)}
              </b>
              <button onClick={() => open("contributions", g)}>
                Registrar progresso
              </button>
            </div>
            <progress value={g.salvo} max={g.alvo} />
            {money(g.salvo)} de {money(g.alvo)}
          </article>
        ))}
      {page !== "goals" &&
        d.budgets
          .filter((b) => b.mes.startsWith(month))
          .map((b) => {
            const spent = sum(
              period.filter(
                (t) => t.tipo === "SAIDA" && t.categoria_id === b.categoria_id,
              ),
            );
            return (
              <article key={b.categoria_id}>
                {label(d.categories, b.categoria_id)}{" "}
                {spent >= b.valor && "· Limite atingido"}
                <progress max={b.valor} value={spent} />
                {money(spent)} de {money(b.valor)}
              </article>
            );
          })}
    </>
  );
}
export function Resources() {
  const { page, data: d, month, money, open, run, go, period } = useApp();
  const add = (k, n) => (
    <button className="primary-button" onClick={() => open(k)}>
      <Plus />
      {n}
    </button>
  );
  if (page === "calendar")
    return (
      <div className="panel">
        <h2>Agenda do mês</h2>
        <Entries rows={[...period].reverse()} />
        <h2>Pendências de outros meses</h2>
        <Entries
          rows={d.transactions
            .filter((t) => t.pendente && !t.data.startsWith(month))
            .reverse()}
        />
      </div>
    );
  if (page === "invoices")
    return (
      <section className="panel">
        <h2>Faturas por vencimento</h2>
        {!d.invoices.length && (
          <Empty>Registre uma compra com cartão para ver a fatura.</Empty>
        )}
        {d.invoices.map((i) => (
          <article key={i.cartao_id + i.mes}>
            <div className="row">
              <strong>
                {label(d.cards, i.cartao_id)} · {date(i.vencimento)}
              </strong>
              {i.aberto > 0 ? (
                <button onClick={() => open("invoice-pay", i)}>
                  Pagar {money(i.aberto)}
                </button>
              ) : (
                "Paga"
              )}
            </div>
            <small>Total {money(i.total)}</small>
          </article>
        ))}
      </section>
    );
  if (["goals", "budgets"].includes(page))
    return (
      <section className="panel">
        {add(page, page === "goals" ? "Criar meta" : "Planejar orçamento")}
        {!d[page].length && <Empty>Crie seu primeiro plano.</Empty>}
        <Progress />
      </section>
    );
  return (
    <>
      <div className="actions">
        {add(
          page,
          {
            accounts: "Adicionar conta",
            categories: "Criar categoria",
            cards: "Novo cartão",
          }[page],
        )}
        {page === "accounts" && add("transfers", "Transferir")}
        {page === "cards" && add("installments", "Registrar compra")}
      </div>
      <div className="grid">
        {d[page].map((a) => (
          <section className="panel" key={a.id}>
            <h2>
              {a.nome} {a.arquivada && "· Arquivada"}
            </h2>
            {page === "cards" ? (
              <p>
                Disponível {money(a.disponivel)} de {money(a.limite)} · Fecha
                dia {a.dia_fechamento}, vence dia {a.dia_vencimento}
              </p>
            ) : page === "accounts" ? (
              <h2>
                {money(
                  d.balance.accounts.find((x) => x.accountId === a.id)?.balance,
                )}
              </h2>
            ) : (
              <div className="swatch" style={{ background: a.cor }} />
            )}
            <div className="actions">
              <button
                onClick={() =>
                  go("ledger", {
                    all: true,
                    [{
                      accounts: "conta_id",
                      cards: "cartao_id",
                      categories: "categoria_id",
                    }[page]]: a.id,
                  })
                }
              >
                Movimentações
              </button>
              {page !== "accounts" && (
                <button onClick={() => open(page, a)}>Editar</button>
              )}
              {page !== "cards" && !a.padrao && !a.arquivada && (
                <button
                  onClick={() =>
                    confirm("Arquivar " + a.nome + "?") &&
                    run(() =>
                      api.command(
                        page === "accounts"
                          ? "archive-account"
                          : "archive-category",
                        { id: a.id },
                      ),
                    )
                  }
                >
                  Arquivar
                </button>
              )}
            </div>
          </section>
        ))}
      </div>
      {page === "accounts" && (
        <section className="panel">
          <h2>Transferências</h2>
          {d.transfers.map((t) => (
            <article key={t.id}>
              {date(t.data)} · {label(d.accounts, t.origem)} →{" "}
              {label(d.accounts, t.destino)} · {money(t.valor)}
            </article>
          ))}
        </section>
      )}
    </>
  );
}
function History({ rows }) {
  return rows.map((a, i) => (
    <article key={i}>
      {a.acao} · {a.canal}
      <small>{new Date(a.instante).toLocaleString("pt-BR")}</small>
    </article>
  ));
}
export function Integration() {
  const { data: d, run, tell } = useApp();
  const base = new URL(api.API_URL, location.origin).href;
  return (
    <>
      <Autonomy
        key={d.preferences.autonomia + String(d.preferences.muse_ativo)}
      />
      <Activity />
      <div className="panel">
        <h2>Muse no WhatsApp</h2>
        <p>
          Consulte saldos e registre despesas pelo WhatsApp. Escolha as
          permissões mínimas. Dados consultados poderão ser enviados à Meta e
          tratados pelas políticas do serviço.
        </p>
        <p>
          Envie as instruções ao Muse e use apenas o formulário seguro para a
          chave. Nunca compartilhe em conversas, mensagens ou e-mails.
          Permissões de escrita podem alterar seus saldos.
        </p>
        <code>{base}/api/integrations/v1</code>
        <div className="actions">
          <a href={base + "/openapi.json"}>OpenAPI JSON</a>
          <button
            onClick={async () => {
              try {
                await navigator.clipboard.writeText(
                  "Configure o Finora usando " +
                    base +
                    "/openapi.json e solicite X-API-Key apenas no formulário seguro. Preserve o UUID em novas tentativas. 202 significa pendente. Em NEEDS_CLARIFICATION, pergunte pelo WhatsApp sobre cada linha incerta e envie apenas as correções com novo UUID. Não presuma pagamento de parcelas. Confirme os valores antes de registrar.",
                );
                tell("Instruções copiadas");
              } catch {
                tell("Cópia indisponível");
              }
            }}
          >
            Copiar prompt
          </button>
        </div>
      </div>
      {d.preferences.muse_ativo && <MuseKeys api={api} />}
      <details className="panel">
        <summary>Uso da API</summary>
        <History rows={d.audit.filter((a) => a.canal === "Muse")} />
      </details>
    </>
  );
}
export function Imports() {
  const { run, data: d, tell, money } = useApp();
  const [rows, set] = useState([]);
  const [report, setReport] = useState();
  async function load(file) {
    set([]);
    try {
      if (!file || file.size > 2000000) throw Error("Use até 2 MB.");
      if (!/\.(csv|ofx)$/i.test(file.name))
        throw Error("Selecione CSV ou OFX.");
      const raw = await file.text();
      if (raw.includes("\0") || /<!ENTITY|<script[\s>]/i.test(raw))
        throw Error("Formato de arquivo inválido.");
      const parsed = parseStatement(raw);
      if (parsed.length > 200)
        throw Error("Importe até 200 registros por vez.");
      set(
        parsed.map((r) => ({
          ...r,
          accountId: d.accounts[0].id,
          categoryId: d.categories[0]?.id,
        })),
      );
    } catch (e) {
      tell(e.message);
    }
  }
  const items = rows.filter((r) => r.include);
  return (
    <section className="panel">
      <h2>Revisar extrato</h2>
      <p>
        OFX ou CSV com data, descrição, valor com sinal e ID opcional. Para
        transferências próprias, deixe as duas linhas desmarcadas e registre uma
        transferência.
      </p>
      <input
        type="file"
        accept=".csv,.ofx"
        onChange={(e) => load(e.target.files[0])}
      />
      {report && (
        <p role="status">
          Lote #{report.batchId} · {report.count} importados · {report.ignored}{" "}
          ignorados · {report.inconsistent} a revisar. Confira os detalhes em
          Muse.
        </p>
      )}
      {rows.map((r, i) => {
        function change(k, v) {
          set(rows.map((t, j) => (i === j ? { ...t, [k]: v } : t)));
        }
        return (
          <article key={i}>
            <label className="permission">
              <input
                type="checkbox"
                checked={!!r.include}
                onChange={(e) => change("include", e.target.checked)}
              />
              {date(r.date)} · {r.description} ·{" "}
              {r.type === "INCOME" ? "+" : "−"}
              {money(r.amount)}
            </label>
            <b>{warning(r, d.transactions)}</b>
            <div className="filters">
              {[
                ["accountId", d.accounts],
                ["categoryId", d.categories],
              ].map(([k, list]) => (
                <select
                  aria-label={k}
                  key={k}
                  value={r[k]}
                  onChange={(e) => change(k, Number(e.target.value))}
                >
                  {list.map((o) => (
                    <option key={o.id} value={o.id}>
                      {o.nome}
                    </option>
                  ))}
                </select>
              ))}
            </div>
          </article>
        );
      })}
      <button
        disabled={!items.length}
        onClick={() =>
          confirm("Importar " + items.length + " registros?") &&
          run(async () => {
            const summary = await api.command("imports", { items });
            setReport(summary);
            set([]);
          })
        }
      >
        Confirmar {items.length} selecionados
      </button>
    </section>
  );
}
