import React from "react";
import {
  House,
  ArrowLeftRight,
  Wallet,
  CalendarDays,
  ChartPie,
  Settings,
  Target,
  CreditCard,
  Receipt,
  Tags,
  MessageCircle,
  Plus,
  PanelLeft,
  ChartNoAxesCombined,
  FileInput,
  Calculator,
} from "lucide-react";
import { useApp } from "../contexts/Finora";
export const pages = {
  home: ["Início", House],
  ledger: ["Extrato", ArrowLeftRight],
  accounts: ["Contas", Wallet],
  cards: ["Cartões", CreditCard],
  invoices: ["Faturas", Receipt],
  categories: ["Categorias", Tags],
  calendar: ["Calendário", CalendarDays],
  goals: ["Metas", Target],
  budgets: ["Orçamentos", ChartNoAxesCombined],
  reports: ["Relatórios", ChartPie],
  imports: ["Importar", FileInput],
  simulator: ["Simulador", Calculator],
  muse: ["Muse", MessageCircle],
  profile: ["Perfil", Settings],
};
export function Navigation({ narrow, toggle }) {
  const { go, page, open, user } = useApp();
  const link = (k) => {
    const [name, Icon] = pages[k];
    return (
      <button
        key={k}
        title={name}
        className={page === k ? "active" : ""}
        onClick={() => go(k)}
      >
        <Icon />
        <span>{name}</span>
      </button>
    );
  };
  return (
    <>
      <aside className="rail">
        <div className="brand">
          <img src="/finora.svg" alt="" />
          {!narrow && "Finora"}
          <button aria-label="Recolher menu" onClick={toggle}>
            <PanelLeft />
          </button>
        </div>
        <nav>{Object.keys(pages).map(link)}</nav>
        <button onClick={() => go("profile")}>
          <b className="avatar">{user.nome?.[0] ?? "F"}</b>
          <span>{user.nome?.split(" ")[0] ?? "Perfil"}</span>
        </button>
      </aside>
      <nav className="bottom">
        {link("home")}
        {link("ledger")}
        <button
          className="add"
          onClick={() => open("new")}
          aria-label="Novo lançamento"
        >
          <Plus />
        </button>
        {link("reports")}
        {link("profile")}
      </nav>
    </>
  );
}
