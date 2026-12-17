# Conector financeiro do Muse

## Arquivo preparado para o conector 2.1.0

[Baixar o contrato com a origem HTTPS preenchida](muse/finora-2.1.0.json). Usar o arquivo somente depois de confirmar que o Render aprovado serve a versão 2.1.0 com as mesmas 30 operações. O campo `openapi` identifica o formato 3.0.3. A versão do Finora para o conector fica em `info.version`. A importação do arquivo não concede acesso aos dados. A chave deve ser cadastrada separadamente no formulário seguro do conector.

A fonte é `src/main/resources/static/openapi.json`. Em uma atualização, executar `node tests/candidato.mjs`, revisar o resultado em `target/finora/muse-2.1.0.json` e atualizar a cópia de distribuição. O teste compara o conteúdo completo após preencher a origem. Nenhum desses passos chama o Muse ou altera o servidor.


Use a URL HTTPS pública do backend seguida de `/api/integrations/v1`. Para desenvolvimento, use `http://localhost:8080/api/integrations/v1` diretamente no backend. O proxy Vite remove o primeiro `/api`. A publicação da branch não ativa o conector em produção.

## Contrato

Envie `X-API-Key` em todas as operações. O proprietário vem da chave. IDs são inteiros positivos de 64 bits, compatíveis com o cadastro existente. Valores em BRL. O aplicativo decide o modo de execução. Peça esclarecimentos no WhatsApp sempre que houver dúvida.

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

Na execução direta a resposta é 201, inclusive na repetição idêntica. No modo Manual, 202 indica pedido pendente.

```json
{"id":42,"type":"EXPENSE","amount":84.90,"description":"Mercado","accountId":1,"categoryId":7,"date":"2026-12-16","status":"PAID"}
```

- `INCOME` ou `EXPENSE`, valor positivo de até 17 dígitos inteiros e duas casas decimais. Descrição obrigatória de até 255 caracteres. Categoria obrigatória.
- Sem `date`, vale a data atual em `America/Sao_Paulo`. Sem `accountId`, vale a conta Principal.
- O saldo acumulado soma as entradas e subtrai as saídas `PAID`. Lançamentos `PENDING` aparecem no histórico e podem ser liquidados pelo aplicativo. O dashboard legado também considera renda mensal e contas fixas planejadas, que ficam fora do saldo bancário.
- Erros de entrada retornam 400, credencial inválida ou revogada 401, escopo insuficiente 403, conta ou categoria indisponível 404, UUID reutilizado com outro conteúdo 409. Exemplo de erro 404 em JSON `{"code":"CATEGORY_NOT_FOUND","message":"Categoria nao encontrada."}`.

## Ativação pelo aplicativo

Consulte o [guia de publicação](PUBLICACAO.md) antes de atualizar o ambiente. O [contrato OpenAPI em JSON](../src/main/resources/static/openapi.json) é servido pelo backend em `/openapi.json`. Ao importar o arquivo local, informe a origem HTTPS do Render para resolver a URL relativa.

1. Entre no aplicativo, abra **Contas** e cadastre as contas adicionais. A conta Principal recebe os lançamentos antigos sem conta.
2. Em **Muse**, comece com **Consultar saldo**, confirme a senha e selecione **Gerar chave**. A chave só aparece na resposta de criação. Copie-a para o formulário seguro do Muse, feche o painel e limpe a área de transferência. Nunca envie o segredo por mensagens.
3. Para ampliar permissões, emita uma nova chave com as permissões necessárias, substitua a anterior no conector, valide e revogue a antiga. A tela lista identificador, permissões, último uso e situação. Em caso de exposição, revogue imediatamente.
4. GET e POST `/muse/keys` e DELETE `/muse/keys/{id}` exigem sessão Bearer do dono. O POST recebe `password` e uma lista `scopes`. O banco retém o hash SHA-256 do segredo aleatório de 32 bytes e um UUID público independente. Nenhuma chave do conector administra outras chaves.

## Aplicativo

Publique backend e frontend juntos. Cadastro e login retornam `{"user":{...},"token":"..."}`. As rotas do aplicativo exigem `Authorization: Bearer <token>` com sessão de 12 horas. O frontend mantém a sessão na aba. Logout via POST /auth/logout retorna 204. O cliente deve fazer login novamente após a atualização. Revise credenciais antigas, sobretudo usuários legados com senha padrão.

Com sessão do aplicativo, GET /contas-bancarias lista as contas e POST /contas-bancarias com `{"nome":"Nubank"}` cria uma conta. A chave do Muse não autoriza essas operações de administração.


## Testes

Use somente um PostgreSQL descartável em 127.0.0.1:55432, banco e usuário postgres com acesso local de teste. O teste insere registros e aplica o schema. Execute `MUSE_TEST_POSTGRES=true bash mvnw test`. Para o frontend, execute `npm ci` e `npm run build` em frontend/.

## Finora · edição parcial em teste

Emita uma nova chave com transactions:update. PATCH /transactions/{id} aceita um objeto com ao menos um de amount, date, status, description, accountId e categoryId. Exemplo: {"status":"PAID"}. A resposta 200 traz a transação inteira. Campos ausentes ficam intactos. Campos desconhecidos, type, null e corpo vazio geram 400 INVALID_REQUEST. Acesso inválido ou revogado gera 401, escopo ausente 403 e referências indisponíveis 404. Use um UUID em Idempotency-Key para repetir a resposta com segurança, inclusive após edições posteriores. Reutilizar o UUID com conteúdo diferente gera 409. Sem UUID o comando atribui valores absolutos.

Contrato conferido com correcao-parcelas-patch-codex.md. Não envie comprovantes reais ao ambiente de teste. Não migre as chaves antigas. Para 4363,00 em 12 parcelas, a distribuição em centavos é 4 × 363,59 e 8 × 363,58. A diferença de 0,04 só deve ser corrigida com autorização.

## Configuração do Muse na versão 2.1 do contrato

Somente depois da implantação autorizada, importe o [OpenAPI desta branch](../src/main/resources/static/openapi.json). Verifique a versão do servidor antes de mudar o conector. A URL antiga pode servir a versão 2.0.0. Preserve o conector do usuário até validar a nova configuração. No computador, abra **Muse**. No celular, abra **Perfil → Muse**.

- **Manual** cria um pedido por escrita. O titular decide em até 24 horas.
- **Inteligente** é o padrão. Lotes, criação e edição de séries, recorrências, pagamento de fatura, exclusão e transferências acima de R$ 1.000 requerem decisão. Os demais registros autorizados são diretos.
- **Autônomo** permite a rotina, inclusive lotes, sem confirmação por operação. Selecione o nível, confira as chaves em uso, marque o consentimento, digite a senha atual e salve. Isso vale para todas as chaves ativas do titular dentro de seus respectivos escopos. A exclusão de lançamento sempre gera pedido. Exclusão de conta e desfazer importação exigem sessão e senha. O Muse não recebe esses comandos.
- Para reduzir a autonomia basta selecionar outro nível e salvar. Desativar o Muse revoga todas as chaves. Uma nova ativação exige confirmação e emissão de outra chave. Nenhuma chave antiga ganha um escopo. Mudar o modo não processa pedidos anteriores. Revise ou rejeite separadamente os pendentes antes de reenviar qualquer lote.

O titular controla o modo em `POST /security/muse`. O conector não pode invocar essa rota com a chave. Novos escopos opcionais são `goals:create`, `goals:update`, `contributions:create`, `budgets:update` e `recurrences:create`. Para importar extratos, solicite somente `imports:create` e as consultas necessárias, tipicamente contas, categorias, lançamentos e saldo. A transferência entre contas próprias utiliza `transfers:create`. Ao substituir uma chave, teste primeiro leituras e só então revogue a anterior.

### Orientação para o assistente no WhatsApp

> Use apenas o endereço e a chave do conector seguro. Nunca peça credenciais por mensagem. Consulte contas e categorias autorizadas antes de classificar. Interprete anexos somente quando o serviço permitir. Em caso de dúvida sobre titularidade, pagamento, referência bancária ou transferência própria, pergunte antes de registrar. Não considere vencimento como prova de pagamento. As alterações afetam apenas o Finora.
>
> Divida o extrato em blocos de até 200 registros. Crie um UUID por bloco e preserve UUID, ordem e corpo durante uma repetição. Use o mesmo identificador bancário de origem quando disponível. Não invente referências. Consulte o saldo antes e depois, se autorizado. Compare com os saldos do extrato e pergunte sobre divergências. Nunca crie um lançamento de ajuste por conta própria.
>
> Em 202, comunique o número do pedido e aguarde o titular. Em 201 de importação, confira count, ignored, inconsistent, impact e issues. Se o status for NEEDS_CLARIFICATION, explique cada dúvida pela linha do lote, aguarde a resposta e envie apenas os itens corrigidos com um novo UUID. Para transferência identificada, confirme que as duas contas são do titular. Registre a transferência apenas uma vez, sem lançar suas duas pernas como receita e despesa.

### Regras de conferência

`POST /imports` recebe `items` com tipo INCOME ou EXPENSE, valor positivo em reais, data ISO, descrição e origem CSV, OFX ou MUSE. Informe conta e categoria por ID ou nome exato sem ambiguidade. Quando houver os dois, devem coincidir. Para extratos já liquidados, a situação omitida significa PAID. Para movimentos previstos, informe PENDING explicitamente. Use as rotas de séries para compras e parcelas.

A referência estável é conferida na mesma conta. Na ausência dela, coincidências de conta, data, tipo, valor e descrição pedem esclarecimento. Referências bancárias diferentes podem representar compras legítimas. Partidas opostas em contas diferentes com mesma data e valor são indícios de transferência. A heurística pode sinalizar casos legítimos ou não reconhecer descrições e datas diferentes. Não há conciliação automática com o banco. O servidor verifica o efeito de cada lote no consolidado e por conta.

Em `Solicitações e atividades`, filtre pelo número, situação ou texto. Revise as linhas, altere dados e desmarque itens antes de aprovar. A decisão encerra o pedido inclusive para as linhas não selecionadas. No histórico, expanda a importação para desfazer com a senha atual. Se uma linha importada tiver sido alterada ou removida, nenhuma linha do lote será retirada. Após desfazer, o UUID antigo ainda devolve o recibo original. Para importar novamente de forma intencional, use outro UUID. Em 429 respeite Retry-After. Em falha de rede, reutilize o UUID em vez de criar outro lote.
