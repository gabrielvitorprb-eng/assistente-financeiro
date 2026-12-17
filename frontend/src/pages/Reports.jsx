import React, { useState } from "react";
import {
  ResponsiveContainer,
  PieChart,
  Pie,
  Tooltip,
  Legend,
  BarChart,
  Bar,
  LineChart,
  Line,
  XAxis,
  YAxis,
  CartesianGrid,
} from "recharts";
import { useApp, net, sum, label } from "../contexts/Finora";
const colors = [
  "#00a77a",
  "#527ecb",
  "#e79654",
  "#996dd9",
  "#db607b",
  "#76b7bc",
];
function grouped(rows, list, key) {
  const cents = new Map();
  for (const row of rows) {
    if (row.tipo === "SAIDA")
      cents.set(
        row[key],
        (cents.get(row[key]) || 0) + Math.round(100 * row.valor),
      );
  }
  return list
    .map((a, i) => ({
      id: a.id,
      name: a.nome,
      value: (cents.get(a.id) || 0) / 100,
      fill: a.cor || colors[i % 6],
    }))
    .filter((r) => r.value);
}
export function Ring({ rows }) {
  const { data: d, money, go, hidden } = useApp();
  const cats = grouped(rows, d.categories, "categoria_id");
  const total = cats.reduce((n, c) => n + c.value, 0);
  return (
    <div className="panel">
      <h2>Despesas por categoria</h2>
      {!cats.length ? (
        <div className="empty">Sem despesas neste mês.</div>
      ) : hidden ? (
        "••••"
      ) : (
        <>
          <div className="ring">
            <ResponsiveContainer width="100%" height={186}>
              <PieChart>
                <Pie
                  isAnimationActive={false}
                  data={cats}
                  dataKey="value"
                  innerRadius={66}
                  outerRadius={86}
                  paddingAngle={2}
                  stroke="none"
                  onClick={(c) => go("ledger", { categoria_id: c.id })}
                />
                <Tooltip formatter={money} />
              </PieChart>
            </ResponsiveContainer>
            <b>{money(total)}</b>
          </div>
          {cats.map((c) => (
            <button
              className="row choice"
              key={c.id}
              onClick={() => go("ledger", { categoria_id: c.id })}
            >
              <span>
                <em style={{ background: c.fill }} />
                {c.name} · {Math.round((c.value * 100) / total)}%
              </span>
              <b>{money(c.value)}</b>
            </button>
          ))}
        </>
      )}
    </div>
  );
}
function Graph({ title, rows, keys, line = false, empty = false }) {
  const { money, hidden } = useApp();
  const Chart = line ? LineChart : BarChart,
    Series = line ? Line : Bar;
  return (
    <section className="panel">
      <h2>{title}</h2>
      {empty || !rows.length ? (
        <div className="empty">Ainda sem dados para este intervalo.</div>
      ) : hidden ? (
        "••••"
      ) : (
        <>
          <ResponsiveContainer width="100%" height={245}>
            <Chart
              data={rows}
              margin={{ top: 8, right: 15, bottom: 2, left: 0 }}
            >
              <CartesianGrid vertical={false} stroke="var(--border)" />
              <XAxis
                dataKey="name"
                tick={{ fontSize: 10, fill: "var(--sub)" }}
              />
              <YAxis
                width={48}
                tickFormatter={(n) =>
                  n.toLocaleString("pt-BR", { notation: "compact" })
                }
                tick={{ fontSize: 10, fill: "var(--sub)" }}
              />
              <Tooltip formatter={money} />
              <Legend />
              {keys.map((k, i) => (
                <Series
                  isAnimationActive={false}
                  key={k}
                  dataKey={k}
                  stroke={colors[i]}
                  fill={colors[i]}
                  strokeWidth={line ? 3 : 0}
                  radius={[5, 5, 0, 0]}
                />
              ))}
            </Chart>
          </ResponsiveContainer>
          <details>
            <summary>Valores por período ou grupo</summary>
            {rows.map((r, i) => (
              <article key={i}>
                {r.name} · {keys.map((k) => k + " " + money(r[k])).join(" · ")}
              </article>
            ))}
          </details>
        </>
      )}
    </section>
  );
}
export default function Reports() {
  const { data: d, period, month } = useApp();
  const [cat, set] = useState("");
  const start = d.accounts.reduce((n, a) => n + a.inicial, 0);
  const series = Array.from({ length: 12 }, (_, i) => {
    const m = new Date(month + "-01T12:00:00");
    m.setMonth(m.getMonth() + i - 5);
    const key = m.toISOString().slice(0, 7);
    const before = d.transactions.filter((t) => t.data.slice(0, 7) <= key);
    const rows = before.filter((t) => t.data.startsWith(key));
    return {
      name: key.slice(5) + "/" + key.slice(2, 4),
      Receitas: sum(rows.filter((t) => t.tipo === "ENTRADA")),
      Despesas: sum(rows.filter((t) => t.tipo === "SAIDA")),
      Saldo: start + net(before.filter((t) => !t.pendente)),
      Projetado: start + net(before),
      Metas: sum(d.contributions.filter((t) => t.data.slice(0, 7) <= key)),
      Gastos: sum(
        rows.filter(
          (t) => t.tipo === "SAIDA" && (!cat || String(t.categoria_id) === cat),
        ),
      ),
    };
  });
  const past = series.slice(0, 6);
  return (
    <>
      <p>
        Valores por competência, incluindo pendências. O saldo realizado inclui
        apenas pagamentos confirmados.
      </p>
      <div className="grid">
        <Ring rows={period} />
        <Graph
          title="Receitas e despesas · 6 meses"
          rows={past}
          keys={["Receitas", "Despesas"]}
          empty={!past.some((r) => r.Receitas || r.Despesas)}
        />
        <Graph
          title="Saldo realizado"
          rows={past}
          keys={["Saldo"]}
          line
          empty={!d.transactions.length && !start}
        />
        <Graph
          title="Projeção com compromissos registrados"
          rows={series.slice(5)}
          keys={["Projetado"]}
          line
          empty={!d.transactions.length && !start}
        />
        <Graph
          title="Aportes acumulados nas metas"
          rows={past}
          keys={["Metas"]}
          line
          empty={!d.contributions.length}
        />
        {[
          [d.accounts, "conta_id", "conta"],
          [d.cards, "cartao_id", "cartão"],
        ].map(([list, key, n]) => (
          <Graph
            key={key}
            title={"Despesas por " + n}
            rows={grouped(period, list, key).map((r) => ({
              name: r.name,
              Despesas: r.value,
            }))}
            keys={["Despesas"]}
          />
        ))}
        <div>
          <select
            aria-label="Filtrar categoria"
            value={cat}
            onChange={(e) => set(e.target.value)}
          >
            <option value="">Todas as categorias</option>
            {d.categories.map((c) => (
              <option key={c.id} value={c.id}>
                {c.nome}
              </option>
            ))}
          </select>
          <Graph
            title="Gastos por categoria · 6 meses"
            rows={past}
            keys={["Gastos"]}
            line
            empty={!past.some((r) => r.Gastos)}
          />
        </div>
      </div>
    </>
  );
}
