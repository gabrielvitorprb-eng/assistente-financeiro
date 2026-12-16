# Testes do Finora

Use PostgreSQL descartável com dados sintéticos e cópia de recuperação anterior à alteração. Nunca direcione testes a dados do usuário. JDK 21. Com servidor local em 127.0.0.1, banco e usuário postgres, execute:

```sh
MUSE_TEST_POSTGRES=true bash mvnw -Dtest.pg.port=55433 clean test
cd frontend
npm ci
node --test src/utils/import.test.js
npm run build
```

Sem MUSE_TEST_POSTGRES a classe de integração é ignorada. Confira o número de testes ignorados. Para teste de ponta a ponta use uma origem local HTTPS ou localhost com VITE_API_URL apontando para o backend de laboratório e FRONTEND_URL com a origem exata do frontend. Nunca inclua credenciais no código.

A suíte cobre o ciclo da chave, concorrência, rollback, saldo, PATCH, séries, transferência, fatura, referência OFX, autorização de exclusão, consumo de código de recuperação e exclusão de perfil sintético. O teste de recuperação insere um hash de teste e não envia e-mail. O teste do limitador de janela não simula o proxy do provedor.

## Verificação de ponta a ponta da fase 7

Os dois roteiros criam usuários e lançamentos fictícios. Reserve um banco descartável, isolado e com cópia de recuperação. O teste de API gera chaves temporárias de uma conta nova, inclusive uma com todas as permissões para conferir o contrato. A execução normal as revoga e encerra as sessões. Os registros sintéticos permanecem no banco para conferência. Em caso de interrupção, confira chaves e sessões antes de encerrar o laboratório. Nunca habilite otimizações do Python que removam as asserções.

1. Inicie o backend com as variáveis privadas do banco de teste, porta 18765 e origem permitida `http://localhost:4173`. Siga o [guia de publicação](PUBLICACAO.md) para o schema. Recompile os recursos do Java após atualizar o JSON.
2. Na raiz, execute `python3 tests/homologacao_api.py local`. O roteiro verifica o contrato publicado e exige sucesso de cada combinação de rota e método. O modo `lab` aponta exclusivamente para o Render de homologação e grava uma nova massa de teste. Use-o somente durante a homologação autorizada.
3. Em `frontend`, execute `VITE_API_URL=http://localhost:18765 npm run build` e `python3 -m http.server 4173 --bind 127.0.0.1 --directory dist`.
4. Em outro terminal, na raiz, use um ambiente Python com Playwright e Chromium. Execute `FINORA_SHOTS=/tmp/finora-shots python3 tests/homologacao_ui.py`. Se usar Chromium do sistema, informe o caminho em `CHROMIUM_PATH`. O roteiro requer contexto limpo e service worker habilitado. A pasta de capturas deve conter somente dados de teste.
5. Na prévia protegida, autentique-se pela Vercel e repita o fluxo com a mesma origem liberada no Render. Confira o host das chamadas, a instalação oferecida pelo navegador, a saída com rede disponível e a recarga offline. Não grave links temporários ou cookies em evidências.

Consulte o [relatório de homologação](HOMOLOGACAO_FINORA.md) para resultados, arquivos, limitações e distinção entre validações locais e externas.
