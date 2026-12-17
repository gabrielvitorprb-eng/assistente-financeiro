import Password from "../components/Password";
import { Recovery, Policy } from "./Security";
import React, { useState, useEffect } from "react";
import { getJson, postJson, putJson, STORAGE_KEY } from "../services/api";
export { AuthScreen, Profile, useStoredUser };
function useStoredUser() {
  const [usuario, setUsuarioState] = useState(() => {
    const stored = window.sessionStorage.getItem(STORAGE_KEY);
    if (!window.sessionStorage.getItem("sessionToken")) {
      window.sessionStorage.removeItem(STORAGE_KEY);
      return null;
    }
    try {
      const { usuarioId } = JSON.parse(stored);
      if (Number.isSafeInteger(usuarioId) && usuarioId > 0) {
        window.sessionStorage.setItem(
          STORAGE_KEY,
          JSON.stringify({ usuarioId }),
        );
        return { usuarioId };
      }
    } catch {
      /* Descartar armazenamento antigo ou incompleto. */
    }
    window.sessionStorage.removeItem(STORAGE_KEY);
    window.sessionStorage.removeItem("sessionToken");
    return null;
  });

  function setUsuario(nextUser) {
    setUsuarioState(nextUser);
    if (nextUser) {
      window.sessionStorage.setItem(
        STORAGE_KEY,
        JSON.stringify({ usuarioId: nextUser.usuarioId }),
      );
    } else {
      window.sessionStorage.removeItem(STORAGE_KEY);
      window.sessionStorage.removeItem("sessionToken");
    }
  }

  return [usuario, setUsuario];
}

function AuthScreen({ onAuthenticated, installation }) {
  const [mode, setMode] = useState("login");
  const [loading, setLoading] = useState(false);
  const [slow, setSlow] = useState(false);
  useEffect(() => {
    if (!loading) return;
    const timer = setTimeout(() => setSlow(true), 8000);
    return () => clearTimeout(timer);
  }, [loading]);
  const [error, setError] = useState("");
  const [form, setForm] = useState({
    nome: "",
    email: "",
    senha: "",
    telefoneWhatsapp: "",
  });

  function updateField(field, value) {
    setForm((current) => ({ ...current, [field]: value }));
  }

  async function submit(event) {
    event.preventDefault();
    if (loading) return;
    if (
      mode === "register" &&
      new FormData(event.currentTarget).get("confirmation") !== form.senha
    )
      return setError("As senhas não coincidem.");
    setLoading(true);
    setError("");

    try {
      const payload =
        mode === "login" ? { email: form.email, senha: form.senha } : form;
      const data = await postJson(
        mode === "login" ? "/auth/login" : "/auth/register",
        payload,
      );
      window.sessionStorage.setItem("sessionToken", data.token);
      onAuthenticated(data.user);
    } catch (err) {
      setError(err.message);
    } finally {
      setSlow(false);
      setLoading(false);
    }
  }

  return (
    <main className="auth-screen">
      <section className="cover">
        <div className="brand">
          <img src="/finora.svg" alt="" />
          Finora
        </div>
        <div>
          <small>FINANÇAS PESSOAIS</small>
          <h1>
            Seu dinheiro,
            <br />
            com clareza.
          </h1>
          <p>
            Organize suas contas, acompanhe seus gastos e planeje os próximos
            passos.
          </p>
        </div>
        <div className="arcs" />
      </section>
      <section className="auth-panel">
        <div>
          <p className="eyebrow">Finora</p>
          <h1>{mode === "login" ? "Entrar" : "Criar conta"}</h1>
        </div>

        {error && <Notice type="error" text={error} />}
        {slow && (
          <p role="status">
            O servidor pode estar iniciando após um período de inatividade.
            Aguarde sem reenviar o formulário.
          </p>
        )}

        <form className="auth-form" onSubmit={submit}>
          {mode === "register" && (
            <label>
              Nome
              <input
                required
                value={form.nome}
                onChange={(event) => updateField("nome", event.target.value)}
              />
            </label>
          )}
          <label>
            Email
            <input
              required
              type="email"
              value={form.email}
              onChange={(event) => updateField("email", event.target.value)}
            />
          </label>
          <label>
            Senha
            <Password
              key={mode}
              label="Senha"
              required
              minLength={mode === "register" ? 10 : undefined}
              autoComplete={
                mode === "register" ? "new-password" : "current-password"
              }
              value={form.senha}
              onChange={(event) => updateField("senha", event.target.value)}
            />
          </label>
          {mode === "register" && (
            <label>
              WhatsApp
              <input
                required
                value={form.telefoneWhatsapp}
                onChange={(event) =>
                  updateField("telefoneWhatsapp", event.target.value)
                }
                placeholder="5534999999999"
              />
            </label>
          )}
          {mode === "register" && (
            <label>
              Confirmar senha
              <Password
                name="confirmation"
                label="Confirmar senha"
                autoComplete="new-password"
                required
              />
            </label>
          )}
          <button className="primary-button" type="submit" disabled={loading}>
            {loading
              ? "Enviando..."
              : mode === "login"
                ? "Entrar"
                : "Cadastrar"}
          </button>
        </form>
        {mode === "login" &&
          (import.meta.env.VITE_MAIL_ENABLED === "false" ? (
            <p>Recuperação por e-mail temporariamente indisponível.</p>
          ) : (
            <Recovery />
          ))}
        {installation}
        <Policy />

        {import.meta.env.VITE_REGISTRATION !== "false" && (
          <button
            className="ghost-button"
            disabled={loading}
            type="button"
            onClick={() => {
              setError("");
              updateField("senha", "");
              setMode(mode === "login" ? "register" : "login");
            }}
          >
            {mode === "login" ? "Criar nova conta" : "Já tenho conta"}
          </button>
        )}
      </section>
    </main>
  );
}

function Profile({ usuario, onProfileLoaded, onProfileSaved }) {
  const [form, setForm] = useState({
    nome: usuario.nome ?? "",
    email: usuario.email ?? "",
    telefoneWhatsapp: usuario.telefoneWhatsapp ?? "",
  });
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState("");

  useEffect(() => {
    let active = true;
    setLoading(true);
    setMessage("");
    getJson(`/usuarios/${usuario.usuarioId}`)
      .then((data) => {
        if (!active) {
          return;
        }
        setForm({
          nome: data.nome ?? "",
          email: data.email ?? "",
          telefoneWhatsapp: data.telefoneWhatsapp ?? "",
        });
        onProfileLoaded(data);
      })
      .catch((err) => {
        if (active) {
          setMessage(err.message);
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });
    return () => {
      active = false;
    };
  }, [usuario.usuarioId]);

  function updateField(field, value) {
    setForm((current) => ({ ...current, [field]: value }));
  }

  async function saveProfile(event) {
    event.preventDefault();
    setSaving(true);
    setMessage("");

    try {
      const telefoneNormalizado = normalizeWhatsappPhone(form.telefoneWhatsapp);
      if (!/^55\d{10,11}$/.test(telefoneNormalizado)) {
        throw new Error(
          "Telefone WhatsApp deve começar com 55 e ter 12 ou 13 dígitos, ou ter DDD + número com 10 ou 11 dígitos.",
        );
      }
      const updatedUser = await putJson(`/usuarios/${usuario.usuarioId}`, form);
      setForm({
        nome: updatedUser.nome ?? "",
        email: updatedUser.email ?? "",
        telefoneWhatsapp: updatedUser.telefoneWhatsapp ?? "",
      });
      onProfileSaved(updatedUser);
    } catch (err) {
      setMessage(err.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="profile-layout">
      <form className="panel form-panel profile-form" onSubmit={saveProfile}>
        <div>
          <p className="eyebrow">Dados da conta</p>
          <h2>Perfil do usuário</h2>
        </div>
        {message && <Notice type="error" text={message} />}
        {loading && <Notice text="Carregando perfil..." />}
        <label>
          Nome
          <input
            required
            value={form.nome}
            onChange={(event) => updateField("nome", event.target.value)}
          />
        </label>
        <label>
          Email
          <input
            required
            type="email"
            readOnly
            value={form.email}
            onChange={(event) => updateField("email", event.target.value)}
          />
        </label>
        <label>
          WhatsApp
          <input
            required
            value={form.telefoneWhatsapp}
            onChange={(event) =>
              updateField("telefoneWhatsapp", event.target.value)
            }
            placeholder="5534997895652"
          />
        </label>
        <div className="form-actions">
          <button
            className="primary-button"
            type="submit"
            disabled={saving || loading}
          >
            {saving ? "Salvando..." : "Salvar perfil"}
          </button>
        </div>
      </form>

      <aside className="panel profile-summary">
        <p className="eyebrow">Contato</p>
        <strong>{form.telefoneWhatsapp || "-"}</strong>
        <span>O Muse é opcional e precisa de uma chave própria.</span>
      </aside>
    </section>
  );
}

function normalizeWhatsappPhone(value) {
  const digits = String(value ?? "")
    .replace(/whatsapp:/i, "")
    .replace(/\+/g, "")
    .replace(/\s/g, "")
    .replace(/[().-]/g, "")
    .trim();
  if (/^\d{10,11}$/.test(digits)) {
    return `55${digits}`;
  }
  return digits;
}

function Notice({ text, type = "info" }) {
  return <div className={`notice ${type}`}>{text}</div>;
}

export function Simulator({ usuario }) {
  const [form, setForm] = useState({
    descricao: "",
    valor: "",
    formaPagamento: "CREDITO",
    quantidadeParcelas: "1",
    anoImpactado: String(new Date().getFullYear()),
    mesImpactado: String(new Date().getMonth() + 1),
  });
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  function updateField(field, value) {
    setForm((current) => ({ ...current, [field]: value }));
  }

  async function submit(event) {
    event.preventDefault();
    setLoading(true);
    setError("");
    setResult(null);

    try {
      const data = await postJson("/simulacoes", {
        descricao: form.descricao,
        valor: Number(form.valor),
        formaPagamento: form.formaPagamento,
        quantidadeParcelas: Number(form.quantidadeParcelas),
        anoImpactado: Number(form.anoImpactado),
        mesImpactado: Number(form.mesImpactado),
        usuarioId: usuario.usuarioId,
      });
      setResult(data);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="simulator-layout">
      <form className="panel form-panel" onSubmit={submit}>
        <label>
          Descrição
          <input
            value={form.descricao}
            onChange={(event) => updateField("descricao", event.target.value)}
          />
        </label>
        <label>
          Valor
          <input
            type="number"
            min="1"
            step="0.01"
            value={form.valor}
            onChange={(event) => updateField("valor", event.target.value)}
          />
        </label>
        <label>
          Forma de pagamento
          <select
            value={form.formaPagamento}
            onChange={(event) =>
              updateField("formaPagamento", event.target.value)
            }
          >
            <option>CREDITO</option>
            <option>PIX</option>
            <option>DEBITO</option>
            <option>DINHEIRO</option>
            <option>BOLETO</option>
          </select>
        </label>
        <div className="form-row">
          <label>
            Parcelas
            <input
              type="number"
              min="1"
              value={form.quantidadeParcelas}
              onChange={(event) =>
                updateField("quantidadeParcelas", event.target.value)
              }
            />
          </label>
          <label>
            Mes
            <input
              type="number"
              min="1"
              max="12"
              value={form.mesImpactado}
              onChange={(event) =>
                updateField("mesImpactado", event.target.value)
              }
            />
          </label>
          <label>
            Ano
            <input
              type="number"
              min="2024"
              value={form.anoImpactado}
              onChange={(event) =>
                updateField("anoImpactado", event.target.value)
              }
            />
          </label>
        </div>
        <button className="primary-button" type="submit" disabled={loading}>
          Simular compra
        </button>
      </form>

      <section className="panel result-panel">
        {error && <Notice type="error" text={error} />}
        {!error && !result && (
          <EmptyState text="Preencha os dados para calcular o impacto da compra no saldo mensal." />
        )}
        {result && (
          <>
            <p className="eyebrow">
              {result.saldoSuficiente ? "Saldo suficiente" : "Atencao ao saldo"}
            </p>
            <h2>{result.mensagem}</h2>
            <div className="result-values">
              <span>
                Antes <strong>{money.format(Number(result.saldoAntes))}</strong>
              </span>
              <span>
                Depois{" "}
                <strong>{money.format(Number(result.saldoDepois))}</strong>
              </span>
            </div>
          </>
        )}
      </section>
    </section>
  );
}

const money = new Intl.NumberFormat("pt-BR", {
  style: "currency",
  currency: "BRL",
});
