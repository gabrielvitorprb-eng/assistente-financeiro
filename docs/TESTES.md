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
