import Password from "../components/Password";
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
        alimentam saldos e relatórios. A aba guarda o identificador do perfil e
        o token de sessão. A preferência de aparência fica no dispositivo. O
        cache offline contém apenas a interface.
      </p>
      <p>
        A API no Render recebe as operações e o Neon armazena os registros. A
        Vercel entrega a interface e pode registrar dados de acesso, como o IP.
        Os provedores podem usar infraestrutura no exterior. Se ativar o Muse,
        informações autorizadas podem ser compartilhadas com a Meta, sujeitas às
        políticas dela. A revogação interrompe acessos futuros.
      </p>
      <p>
        Quando configurado, o serviço de e-mail recebe o endereço e um código
        temporário, válido por 15 minutos. Pedidos do Muse expiram em 24 horas.
        As decisões, recibos e movimentos ficam no histórico da conta. Em Muse,
        pause o compartilhamento e revogue as chaves a qualquer momento.
        Mensagens e anexos enviados ao WhatsApp seguem as políticas da Meta.
      </p>
      <p>
        {import.meta.env.VITE_PRIVACY_CONTACT
          ? "Contato de privacidade · " + import.meta.env.VITE_PRIVACY_CONTACT
          : "Canal de privacidade pendente de definição. Uso restrito a testes."}
      </p>
      <p>
        Você pode consultar, corrigir e exportar registros, revogar acessos e
        solicitar exclusão no perfil. A exclusão no aplicativo não apaga
        imediatamente as cópias de recuperação. A retenção dessas cópias exige
        revisão. O controlador, contato de privacidade, bases legais e prazos de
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
    const fields = Object.fromEntries(new FormData(form));
    if ("repeat" in fields && fields.password !== fields.repeat)
      return set("As senhas não coincidem.");
    delete fields.repeat;
    lock(true);
    try {
      await postJson("/security/" + path, fields);
      form.reset();
      if (exit) {
        sessionStorage.clear();
        location.replace("/");
        return;
      }
      set(
        path === "forgot"
          ? "Se houver um perfil verificado, confira sua caixa de entrada."
          : path === "address" || (path === "verify" && !inputs.length)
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
          {type === "password" ? (
            <Password
              name={field}
              label={label}
              autoComplete={
                field === "current" || path === "address" || path === "remove"
                  ? "current-password"
                  : "new-password"
              }
              required
            />
          ) : (
            <input name={field} type={type} autoComplete="off" required />
          )}
        </label>
      ))}
      {["password", "reset"].includes(path) && (
        <label>
          Confirmar senha
          <Password
            name="repeat"
            label="Confirmar senha"
            autoComplete="new-password"
            required
          />
        </label>
      )}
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
              <Action path="verify" title="Enviar ou reenviar código" />
              <Action
                path="verify"
                inputs={[code]}
                title="Confirmar e-mail"
                done={() => location.reload()}
              />
            </>
          )
        )}
        {state?.mail && state?.verified && (
          <details>
            <summary>Alterar e-mail</summary>
            <p>
              O endereço só muda após confirmar o código enviado ao novo e-mail.
              A confirmação encerra as sessões e revoga as chaves.
            </p>
            <Action
              path="address"
              title="Enviar código ao novo endereço"
              inputs={[
                ["email", "Novo e-mail", "email"],
                ["password", "Senha atual"],
              ]}
            />
            <Action
              path="confirm-address"
              title="Confirmar novo e-mail"
              inputs={[code]}
              exit
            />
          </details>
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
