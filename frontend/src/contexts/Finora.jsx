import { createContext, useContext } from "react";
export const Finora = createContext(null);
export const useApp = () => useContext(Finora);
export const brl = (n) =>
  Number(n).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
export const today = () => new Date().toLocaleDateString("sv-SE");
export const date = (s) => s?.split("-").reverse().join("/");
export const sum = (rows) =>
  rows.reduce((v, r) => v + Math.round(100 * r.valor), 0) / 100;
export const net = (rows) =>
  sum(rows.filter((t) => t.tipo === "ENTRADA")) -
  sum(rows.filter((t) => t.tipo === "SAIDA"));
export const label = (list, id) => list.find((a) => a.id === id)?.nome || "—";
