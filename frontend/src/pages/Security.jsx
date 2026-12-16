import React, { useState, useEffect } from "react";
import { getJson, postJson } from "../services/api";

export function Policy() {
  return (
    <details className="panel">
      <summary>Privacidade e termos de teste</summary>
      <p>
        Ambiente experimental. Utilize apenas dados sintéticos. Não envie
        documentos, senhas de banco ou números de cartão. As projeções dependem
        dos lançamentos e não são aconselhamento financeiro.
      </p>
      <p>
        Nome, e-mail e telefone identificam o perfil. Registros financeiros
        alimentam saldos e relatórios. A aplicação usa armazenamento de sessão
        na aba e grava a aparência no dispositivo. O cache offline contém apenas
        a interface.
      </p>
      <p>
        Neon, Render e Vercel processam dados para operar o serviço e podem
        utilizar infraestrutura no exterior. Se ativar o Muse, informações
        autorizadas podem ser compartilhadas com a Meta, sujeitas às políticas
        dela. A revogação interrompe acessos futuros.
      </p>
      <p>
        Você pode consultar, corrigir e exportar registros, revogar acessos e
        solicitar exclusão no perfil. Cópias de recuperação podem permanecer até
        expirar. O controlador, contato de privacidade, bases legais e prazos de
        retenção precisam ser formalizados antes da abertura ao público.
      </p>
    </details>
  );
}
function Action({ path, title, inputs = [], exit = false, done }) {
  const [msg, set] = useState(""),
    [busy, lock] = useState(false);
  async function submit(e) {
    e.preventDefault();
    const form = e.currentTarget;
    if (exit && !confirm("Confirmar? Essa ação encerrará suas sessões."))
      return;
    lock(true);
    try {
      await postJson(
        "/security/" + path,
        Object.fromEntries(new FormData(form)),
      );
      form.reset();
      if (exit) {
        sessionStorage.clear();
        location.replace("/");
        return;
      }
      set(
        path === "forgot"
          ? "Se houver um perfil verificado, confira sua caixa de entrada."
          : path === "verify" && !inputs.length
            ? "Confira o código no seu e-mail."
            : "Concluído.",
      );
      done?.();
    } catch (e) {
      set(e.message);
    } finally {
      lock(false);
    }
  }
  return (
    <form onSubmit={submit}>
      {inputs.map(([field, label, type = "password"]) => (
        <label key={field}>
          {label}
          <input name={field} type={type} autoComplete="off" required />
        </label>
      ))}
      <button disabled={busy}>{title}</button>
      {msg && <p role="status">{msg}</p>}
    </form>
  );
}
const code = ["code", "Código recebido", "text"],
  password = ["password", "Nova senha · mínimo de 10 caracteres"];
export function Recovery() {
  return (
    <details>
      <summary>Esqueci minha senha</summary>
      <Action
        path="forgot"
        title="Solicitar código"
        inputs={[["email", "E-mail verificado", "email"]]}
      />
      <Action path="reset" title="Redefinir senha" inputs={[code, password]} />
    </details>
  );
}
export function Security() {
  const [state, set] = useState(null);
  const load = () =>
    getJson("/security")
      .then(set)
      .catch(() => set(null));
  useEffect(() => {
    load();
  }, []);
  return (
    <>
      <section className="panel">
        <h2>Segurança</h2>
        <p>
          {state?.sessions} sessões ativas ·{" "}
          {state?.verified ? "E-mail verificado" : "E-mail não verificado"}
        </p>
        {!state?.mail ? (
          <p>Envio de e-mail indisponível neste ambiente.</p>
        ) : (
          !state.verified && (
            <>
              <Action path="verify" title="Enviar código" />
              <Action
                path="verify"
                inputs={[code]}
                title="Confirmar e-mail"
                done={load}
              />
            </>
          )
        )}
        <Action path="sessions" title="Encerrar todas as sessões" exit />
        <details>
          <summary>Alterar senha e revogar chaves</summary>
          <Action
            path="password"
            inputs={[["current", "Senha atual"], password]}
            title="Salvar nova senha"
            exit
          />
        </details>
        <details>
          <summary>Excluir minha conta</summary>
          <p>
            A exclusão remove permanentemente os dados financeiros deste perfil.
            Exporte uma cópia antes de prosseguir.
          </p>
          <Action
            path="remove"
            title="Excluir definitivamente"
            inputs={[
              ["password", "Senha atual"],
              ["confirmation", "Digite EXCLUIR MINHA CONTA", "text"],
            ]}
            exit
          />
        </details>
      </section>
      <Policy />
    </>
  );
}
