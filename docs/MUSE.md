# Conector financeiro do Muse

Use a URL HTTPS pública do backend seguida de `/api/integrations/v1`. Para desenvolvimento, use `http://localhost:8080/api/integrations/v1` diretamente no backend. O proxy Vite remove o primeiro `/api`. A publicação da branch não ativa o conector em produção.

## Contrato

Envie `X-API-Key` em todas as operações. O proprietário vem da chave. IDs são inteiros positivos de 64 bits, compatíveis com o cadastro existente. Valores em BRL. Recomenda-se pedir confirmação antes de cada inclusão no WhatsApp.

| Método e caminho | Escopo | Exemplo de resposta 200 |
|---|---|---|
| GET /balance | balance:read | `{"total":100,"accounts":[{"accountId":1,"balance":100}]}` |
| GET /accounts | accounts:read | `[{"id":1,"name":"Principal","isDefault":true}]` |
| GET /categories | categories:read | `[{"id":7,"name":"Mercado"}]` |
| GET /transactions?from=2026-12-01&to=2026-12-31&limit=50 | transactions:read | `[{"id":42,"type":"EXPENSE","amount":84.90,"description":"Mercado","accountId":1,"categoryId":7,"date":"2026-12-16","status":"PAID"}]` |

Filtros opcionais, datas inclusivas em ordem decrescente e desempate pelo maior ID. O limite padrão é 50, de 1 a 200.

### POST /transactions

Exige `transactions:create`, `Content-Type: application/json` e `Idempotency-Key` com um UUID novo por lançamento. Para repetir, mantenha o UUID e o corpo. O servidor guarda a resposta original por usuário mesmo após rotação de chave, edição ou exclusão do lançamento.

```json
{"type":"EXPENSE","amount":84.90,"description":"Mercado","accountId":1,"categoryId":7,"date":"2026-12-16","status":"PAID"}
```

Resposta 201, inclusive na repetição idêntica.

```json
{"id":42,"type":"EXPENSE","amount":84.90,"description":"Mercado","accountId":1,"categoryId":7,"date":"2026-12-16","status":"PAID"}
```

- `INCOME` ou `EXPENSE`, valor positivo de até 17 dígitos inteiros e duas casas decimais. Descrição obrigatória de até 255 caracteres. Categoria obrigatória.
- Sem `date`, vale a data atual em `America/Sao_Paulo`. Sem `accountId`, vale a conta Principal.
- O saldo acumulado soma as entradas e subtrai as saídas `PAID`. Lançamentos `PENDING` aparecem no histórico e podem ser liquidados pelo aplicativo. O dashboard mensal também considera renda mensal e contas fixas planejadas, que ficam fora do saldo bancário.
- Erros de entrada retornam 400, credencial inválida ou revogada 401, escopo insuficiente 403, conta ou categoria indisponível 404, UUID reutilizado com outro conteúdo 409. Exemplo de erro 404 em JSON `{"code":"CATEGORY_NOT_FOUND","message":"Categoria nao encontrada."}`.

## Ativação pelo administrador

Faça backup e valide a atualização em homologação. O backend usa PostgreSQL, Hibernate com ddl-auto=update e o script idempotente muse.sql após a inicialização do JPA. O usuário de banco precisa de permissão de DDL. Cada usuário tem uma conta Principal. Lançamentos sem conta ou status continuam vinculados logicamente à Principal como pagos. A migração não redistribui nem apaga lançamentos históricos.

Gere 32 bytes aleatórios em um gerenciador de segredos e codifique em hexadecimal (64 caracteres). Calcule localmente o SHA-256 do texto exato da chave, sem quebra de linha. Por exemplo, em Python, use entrada oculta e imprima somente o hash.

```sh
python3 -c 'import getpass,hashlib; print(hashlib.sha256(getpass.getpass("Chave: ").encode()).hexdigest())'
```

No psql, defina as variáveis owner e digest com o ID confirmado e o hash hexadecimal. Comece só com consulta de saldo. Envie a chave original apenas pelo cadastro seguro do Muse. Evite registrá-la no histórico, em logs ou no repositório.

```sql
insert into integration_keys(digest,usuario_id,scopes)
values (:'digest', :owner, array['balance:read']);
```

Após validar a consulta e autorizar a criação, habilite os escopos necessários.

```sql
update integration_keys set scopes=array['balance:read','accounts:read','categories:read',
    'transactions:read','transactions:create']
where usuario_id=:owner and digest=:'digest' and revoked_at is null;
select scopes,last_used_at,revoked_at from integration_keys where usuario_id=:owner;
```

Para revogar uma chave, execute separadamente o comando abaixo.

```sql
update integration_keys set revoked_at=now() where usuario_id=:owner and digest=:'digest';
```

## Aplicativo e Twilio

Publique backend e frontend juntos. Cadastro e login retornam `{"user":{...},"token":"..."}`. As rotas do aplicativo exigem `Authorization: Bearer <token>` com sessão de 12 horas. O frontend mantém a sessão na aba. Logout via POST /auth/logout retorna 204. O cliente deve fazer login novamente após a atualização. Revise credenciais antigas, sobretudo usuários legados com senha padrão.

Com sessão do aplicativo, GET /contas-bancarias lista as contas e POST /contas-bancarias com `{"nome":"Nubank"}` cria uma conta. A chave do Muse não autoriza essas operações de administração.

O simulador JSON exige a sessão do dono do telefone. Para os dois webhooks de formulário Twilio, configure TWILIO_AUTH_TOKEN e PUBLIC_API_URL (origem HTTPS externa sem barra final). Registre a URL exata sem parâmetros de consulta. Sem assinatura válida, o servidor retorna 401.

## Testes

Use somente um PostgreSQL descartável em 127.0.0.1:55432, banco e usuário postgres com acesso local de teste. O teste insere registros e aplica o schema. Execute `MUSE_TEST_POSTGRES=true bash mvnw test`. Para o frontend, execute `npm ci` e `npm run build` em frontend/.
