import React, { useEffect, useState } from 'react';

const permissions = {
  'balance:read': 'Consultar saldo',
  'accounts:read': 'Listar contas',
  'categories:read': 'Listar categorias',
  'transactions:read': 'Consultar lançamentos',
  'transactions:create': 'Criar receitas e despesas',
  'transactions:update': 'Editar lançamentos (altera saldos)',
};

export function MuseKeys({ api }) {
  const [keys, setKeys] = useState([]);
  const [issued, setIssued] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [copied, setCopied] = useState(false);

  async function refresh() {
    setKeys(await api.getJson('/muse/keys'));
  }

  useEffect(() => { refresh().catch(e => setError(e.message)); }, []);

  async function issue(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const scopes = data.getAll('scope');
    if (!scopes.length) return setError('Selecione pelo menos uma permissão.');
    setBusy(true);
    setError('');
    try {
      const result = await api.postJson('/muse/keys', { scopes, password: data.get('password') });
      form.reset();
      setIssued(result);
      setCopied(false);
      await refresh();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function revoke(id) {
    if (!window.confirm('Revogar esta chave? O Muse perderá o acesso por ela imediatamente.')) return;
    setBusy(true);
    setError('');
    try {
      await api.deleteJson('/muse/keys/' + id, 'acesso');
      if (issued?.id === id) setIssued(null);
      await refresh();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return <div className="settings-layout">
    {error && <p role="alert">{error}</p>}
    {issued ? <section className="panel form-panel">
      <h2>Chave gerada · {issued.id.slice(0, 8)}</h2>
      <p>Esta é a única exibição. Cole a chave apenas no cadastro seguro do Muse.</p>
      <input aria-label="Nova chave" readOnly value={issued.key} onFocus={e => e.target.select()} />
      <div className="form-actions">
        <button className="primary-button" onClick={async () => {
          try { await navigator.clipboard.writeText(issued.key); setCopied(true); }
          catch { setError('Selecione o texto da chave e copie manualmente.'); }
        }}>{copied ? 'Copiada' : 'Copiar chave'}</button>
        <button className="ghost-button" onClick={() => setIssued(null)}>Fechar</button>
      </div>
    </section> : <form className="panel form-panel" onSubmit={issue}>
      <h2>Nova chave do Muse</h2>
      <p>Comece pelo saldo. Selecione apenas as permissões que o Muse precisa usar.</p>
      {Object.entries(permissions).map(([scope, label]) => <label className="permission" key={scope}>
        <input type="checkbox" name="scope" value={scope} defaultChecked={scope === 'balance:read'} />{label}
      </label>)}
      <label>Confirme sua senha<input type="password" name="password" autoComplete="current-password" required /></label>
      <button className="primary-button" disabled={busy}>Gerar chave</button>
    </form>}
    <section className="panel form-panel">
      <h2>Chaves da integração</h2>
      {!keys.length && <p>Nenhuma chave cadastrada.</p>}
      {keys.map(k => <article className="settings-row" key={k.id}>
        <div><strong>{k.id.slice(0, 8)} · {k.revokedAt ? 'Revogada' : 'Ativa'}</strong>
          <p>{k.scopes.map(s => permissions[s]).join(' · ')}</p>
          <small>Último uso · {k.lastUsedAt ? new Date(k.lastUsedAt).toLocaleString('pt-BR') : 'Nunca'}</small>
        </div>
        {!k.revokedAt && <button className="ghost-button" disabled={busy} onClick={() => revoke(k.id)}>Revogar</button>}
      </article>)}
    </section>
  </div>;
}

export function Accounts({ accounts, create }) {
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    setBusy(true);
    setError('');
    try {
      await create(form.elements.nome.value.trim());
      form.reset();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }
  return <div className="settings-layout">
    <form className="panel form-panel" onSubmit={submit}>
      <h2>Nova conta</h2>
      <label>Nome da conta<input name="nome" maxLength={100} required placeholder="Ex.: Nubank ou Carteira" /></label>
      {error && <p role="alert">{error}</p>}
      <button className="primary-button" disabled={busy}>Cadastrar conta</button>
    </form>
    <section className="panel form-panel">
      <h2>Minhas contas</h2>
      <p>Escolha uma conta ao criar ou editar um lançamento.</p>
      {accounts.map(a => <div className="settings-row" key={a.id}>
        <strong>{a.name}</strong>{a.isDefault && <span className="type-pill income">Padrão</span>}
      </div>)}
    </section>
  </div>;
}
