import { Security } from "./pages/Security";
import React, { useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import {
  Eye,
  EyeOff,
  Plus,
  LogOut,
  RefreshCw,
  Sun,
  Moon,
  Monitor,
  Download,
} from "lucide-react";
import { AuthScreen, useStoredUser, Profile, Simulator } from "./pages/Auth";
import { Navigation, pages } from "./layouts/Navigation";
import { Finora, brl, today } from "./contexts/Finora";
import * as api from "./services/api";
import {
  Dashboard,
  Ledger,
  Resources,
  Integration,
  Imports,
} from "./pages/Finance";
const Reports = React.lazy(() => import("./pages/Reports"));
import Editor from "./components/Editor";
import "@fontsource-variable/manrope/index.css";
import "./styles.css";

import { usePwa } from "./hooks/usePwa";
function App() {
  const { online, update, installError, installed, install } = usePwa();
  const installation = installed ? (
    <p role="status">Finora instalado</p>
  ) : (
    <details className="panel">
      <summary>Instalar o Finora</summary>
      {installError && (
        <p role="alert">
          Instalação indisponível. Confira a conexão, o endereço seguro e a
          autorização de acesso à prévia.
        </p>
      )}
      {install && (
        <button type="button" className="primary-button" onClick={install}>
          Instalar neste dispositivo
        </button>
      )}
      <p>
        Android · No menu do Chrome, escolha Instalar aplicativo ou Adicionar à
        tela inicial.
      </p>
      <p>
        iPhone · No Safari, toque em Compartilhar, Adicionar à Tela de Início e
        Adicionar.
      </p>
      <p>
        Abra pelo ícone e entre com sua conta. A prévia pode pedir acesso à
        Vercel. Sem conexão, as finanças ficam ocultas.
      </p>
    </details>
  );
  const banner = update && (
    <button className="toast" onClick={update}>
      Nova versão disponível · Atualizar
    </button>
  );

  useEffect(() => {
    const restore = (e) => {
      if (e.persisted) location.reload();
    };
    window.addEventListener("pageshow", restore);
    return () => window.removeEventListener("pageshow", restore);
  }, []);
  const [user, setUser] = useStoredUser();
  const [page, setPage] = useState("home"),
    [month, setMonth] = useState(today().slice(0, 7));
  const [data, setData] = useState(null),
    [busy, setBusy] = useState(false),
    [modal, setModal] = useState(null);
  const [hidden, hide] = useState(false),
    [narrow, collapse] = useState(false),
    [filter, setFilter] = useState({});
  const [notice, tell] = useState(""),
    [error, fail] = useState("");
  const [theme, setTheme] = useState(
    localStorage.getItem("appearance") || "auto",
  );
  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    localStorage.setItem("appearance", theme);
  }, [theme]);
  function go(next, filters = {}) {
    setPage(next);
    setFilter(filters);
    setModal(null);
    window.scrollTo(0, 0);
  }
  function open(kind, row = {}) {
    fail("");
    setModal({ kind, row, id: crypto.randomUUID() });
  }
  const [verify, requireVerification] = useState(false);
  useEffect(() => {
    if (!online) {
      setData(null);
      setModal(null);
      fail("");
      tell("");
    }
  }, [online]);
  async function refresh() {
    const session = sessionStorage.getItem("sessionToken");
    const security = data ? {} : await api.getJson("/security");
    if (session !== sessionStorage.getItem("sessionToken")) return;
    if (security.required && !security.verified) {
      requireVerification(true);
      return;
    }
    const [d, keys, profile] = await Promise.all([
      api.getJson("/finora"),
      api.getJson("/muse/keys"),
      user.nome ? null : api.getJson(`/usuarios/${user.usuarioId}`),
    ]);
    if (
      navigator.onLine &&
      session === sessionStorage.getItem("sessionToken")
    ) {
      if (profile) setUser(profile);
      setData({ ...d, keys });
    }
  }
  async function run(task, success = "Alteração salva") {
    setBusy(true);
    fail("");
    tell("");
    try {
      await task();
      setModal(null);
      tell(success);
      await refresh();
    } catch (e) {
      fail(e.message || "Confira sua conexão.");
    } finally {
      setBusy(false);
    }
  }
  useEffect(() => {
    if (user && online) run(async () => {}, "");
  }, [user?.usuarioId, online]);
  useEffect(() => {
    const t = setTimeout(() => tell(""), 4500);
    return () => clearTimeout(t);
  }, [notice]);
  async function logout() {
    setBusy(true);
    try {
      await api.apiFetch("/auth/logout", {
        method: "POST",
        signal: AbortSignal.timeout(4000),
      });
    } catch {
    } finally {
      sessionStorage.clear();
      window.location.replace("/");
    }
  }
  const money = hidden ? () => "••••" : brl;
  const appearance = (
    <div className="actions">
      {[
        ["light", "Claro", Sun],
        ["dark", "Escuro", Moon],
        ["auto", "Automático", Monitor],
      ].map(([v, n, Icon]) => (
        <button key={v} onClick={() => setTheme(v)} aria-pressed={theme === v}>
          <Icon />
          {n}
        </button>
      ))}
    </div>
  );
  if (!online)
    return (
      <div className="panel">
        <h1>Sem conexão</h1>
        <p>Reconecte-se para acessar suas finanças.</p>
        <button onClick={() => location.reload()}>Tentar novamente</button>
        {user && <button onClick={logout}>Sair neste dispositivo</button>}
      </div>
    );
  if (!user)
    return (
      <>
        {banner}
        <AuthScreen onAuthenticated={setUser} installation={installation} />
        <div className="login-theme">{appearance}</div>
      </>
    );
  if (verify)
    return (
      <main className="panel">
        <h1>Confirme seu e-mail para continuar</h1>
        <Security />
        <button onClick={logout}>Sair</button>
      </main>
    );
  const ctx = {
    close: () => setModal(null),
    user,
    data,
    month,
    go,
    open,
    run,
    money,
    hidden,
    busy,
    page,
    refresh,
    filter,
    modal,
    error,
    tell,
  };
  const period =
    data?.transactions.filter((t) => t.data.startsWith(month)) || [];
  const account = (
    <>
      <div className="panel">
        <h2>Aparência</h2>
        {appearance}
      </div>
      <div className="panel mobilemenu">
        {Object.entries(pages).map(([k, [title, I]]) => (
          <button key={k} onClick={() => go(k)}>
            <I />
            {title}
          </button>
        ))}
      </div>
      {installation}
      <Security />
      <Profile
        usuario={user}
        onProfileLoaded={setUser}
        onProfileSaved={(v) => {
          setUser(v);
          tell("Perfil salvo");
        }}
      />
      <div className="panel actions">
        <button
          onClick={() =>
            run(
              async () =>
                download("finora.json", {
                  perfil: user,
                  ...(await api.getJson("/finora/export")),
                }),
              "Exportação gerada",
            )
          }
        >
          <Download />
          Exportar dados
        </button>
        <button onClick={logout}>
          <LogOut />
          Sair
        </button>
      </div>
    </>
  );
  return (
    <Finora.Provider value={{ ...ctx, period }}>
      <div className={"app " + (narrow ? "narrow" : "")}>
        {banner}
        <Navigation narrow={narrow} toggle={() => collapse(!narrow)} />
        <main className="workspace">
          <header>
            <div>
              <small className="overline">
                {page === "home" ? "VISÃO GERAL" : "FINORA"}
              </small>
              <h1>
                {page === "home"
                  ? user.nome
                    ? "Olá, " + user.nome.split(" ")[0]
                    : "Finora"
                  : pages[page][0]}
              </h1>
            </div>
            <div className="actions">
              <button
                aria-label="Ocultar ou mostrar valores"
                onClick={() => hide(!hidden)}
              >
                {hidden ? <EyeOff /> : <Eye />}
              </button>
              <button
                title="Atualizar"
                onClick={() => run(async () => {}, "Atualizado")}
              >
                <RefreshCw className={busy ? "spin" : ""} />
              </button>
              <button
                className="primary-button desktop"
                onClick={() => open("new")}
              >
                <Plus />
                Novo lançamento
              </button>
            </div>
          </header>
          {["home", "calendar", "reports", "budgets", "ledger"].includes(
            page,
          ) && (
            <div className="period">
              <input
                aria-label="Período"
                type="month"
                value={month}
                onChange={(e) => e.target.value && setMonth(e.target.value)}
              />
              <span>{busy ? "Atualizando…" : "Valores em reais"}</span>
            </div>
          )}
          {notice && (
            <div className="toast" role="status">
              {notice}
            </div>
          )}
          {error && !modal && <p role="alert">{error}</p>}
          {data ? (
            <div className="stack" key={page}>
              {page === "home" ? (
                <Dashboard />
              ) : page === "ledger" ? (
                <Ledger />
              ) : page === "reports" ? (
                <React.Suspense
                  fallback={<p role="status">Carregando gráficos…</p>}
                >
                  <Reports />
                </React.Suspense>
              ) : page === "profile" ? (
                account
              ) : page === "muse" ? (
                <Integration />
              ) : page === "imports" ? (
                <Imports />
              ) : page === "simulator" ? (
                <Simulator usuario={user} />
              ) : (
                <Resources />
              )}
            </div>
          ) : busy ? (
            <p role="status">Carregando suas informações…</p>
          ) : (
            <div className="actions">
              <button onClick={() => run(async () => {}, "")}>
                Tentar novamente
              </button>
              <button onClick={logout}>Voltar ao login</button>
            </div>
          )}
          {modal && <Editor key={modal.id} />}
        </main>
      </div>
    </Finora.Provider>
  );
}
function download(name, data) {
  const a = document.createElement("a");
  a.href = URL.createObjectURL(
    new Blob([JSON.stringify(data, null, 2)], { type: "application/json" }),
  );
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 5000);
}
createRoot(document.getElementById("root")).render(<App />);
