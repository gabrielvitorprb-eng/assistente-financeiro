# Finora 2.0 · Relatório de homologação

**Parecer da fase 7 — disponível para avaliação privada com dados fictícios.** A revisão `89e9820` passou pelos testes funcionais descritos abaixo. O aceite pelo WhatsApp, a instalação em aparelhos físicos, a entrega de e-mail e a revisão de privacidade continuam pendentes. A versão não está liberada para uso público ou dados reais.

## Onde testar

| Recurso | Endereço |
|---|---|
| Aplicativo · prévia protegida | [Abrir Finora na Vercel](https://finora-v2-lab-gv86-gabrielvitorprb-engs-projects.vercel.app/) |
| Backend HTTPS · Render Free | [https://finora-v2-lab-gv86.onrender.com](https://finora-v2-lab-gv86.onrender.com) |
| Base das operações do Muse | `https://finora-v2-lab-gv86.onrender.com/api/integrations/v1` |
| OpenAPI JSON · versão 2.0.0 | [https://finora-v2-lab-gv86.onrender.com/openapi.json](https://finora-v2-lab-gv86.onrender.com/openapi.json) |
| Código executado | [89e9820](https://github.com/gabrielvitorprb-eng/assistente-financeiro/commit/89e9820ca002a246b93687b807f2e222fcb4720f) · [branch](https://github.com/gabrielvitorprb-eng/assistente-financeiro/tree/feature/finora-v2) |

Use a URL completa da prévia, que corresponde à origem autorizada no backend. Se aparecer o login da Vercel, entre com uma conta com acesso ao projeto. No Finora, escolha **Criar nova conta** e use uma identidade fictícia com senha exclusiva. As contas da homologação anterior não foram copiadas. O primeiro acesso ao Render gratuito pode demorar após inatividade. A raiz do backend não é a tela de login.

### Roteiro de aceite

1. Cadastre uma conta fictícia e registre uma receita e uma despesa. Confira os saldos, abra **Relatórios**, filtre uma categoria e consulte os lançamentos.
2. Crie um cartão com limite de R$ 6.000, fechamento dia 15 e vencimento dia 22. Registre R$ 4.363,00 em 12 vezes em 16/08/2026. A primeira fatura vence em 22/09/2026. Pague-a uma vez e confira o saldo e as demais parcelas.
3. Para o Muse, use uma configuração separada no laboratório. Importe o JSON acima e confira a base HTTPS. Comece com `balance:read`. Se for testar edição, gere uma chave temporária com os escopos necessários, incluindo `transactions:update`, e cadastre-a somente no campo seguro do conector. Consulte o [guia de integração](MUSE.md). Nunca envie a chave pelo chat. Preserve o conector anterior.
4. Revise solicitações de maior risco em **Muse**. Apenas a sessão autenticada aprova. Revogue a chave ao terminar. Saia com internet e confira a tela offline.

## Ambientes e preservação

- A branch `feature/finora-v2` parte de `234ddcd`. A referência de `feature/muse-integration` e a do [PR #1](https://github.com/gabrielvitorprb-eng/assistente-financeiro/pull/1) continuaram nesse commit. O PR permanece aberto, sem merge. A homologação anterior e a produção do Assistente Financeiro ficaram fora dos destinos de teste.
- O serviço separado `finora-v2-lab-gv86` no Render ficou em `live`. A prévia do projeto separado na Vercel Hobby ficou em `READY`, com destino `staging`. Ambos executam `89e9820`. Os commits posteriores guardam testes, evidências e documentação. O domínio padrão criado pela Vercel na inicialização do projeto de teste não é o endereço de aceite. A prévia não foi promovida.
- Neon Free, projeto exclusivo do laboratório, branch `patch-86b1112`. O ponto de recuperação `backup-antes-financeiro` foi criado antes da atualização financeira. A restauração completa desse backup não foi ensaiada. Nenhuma contratação, promoção de plano ou operação em banco de produção.
- Na base de ensaio, havia 1 usuário e 2 lançamentos antes da atualização. Após a migração e antes dos novos testes, as contagens continuavam em 1 e 2 e a tabela `series_financeiras` existia. Os dois registros iniciais permaneceram pagos e somavam R$ 368,26 na conferência final.
- Depois dos testes de interface e das duas rodadas de API, havia 4 usuários fictícios, 50 lançamentos e 5 séries. Cada usuário tinha uma conta padrão. O laboratório registrava 5 chaves revogadas, **zero chaves ativas, zero sessões válidas do Finora e zero solicitações em aberto**. Os dados de ensaio foram mantidos para conferência.

## Resultado dos testes

| Verificação | Resultado observado |
|---|---|
| Java 21, Maven e PostgreSQL local descartável | 14 testes aprovados, 0 falhas, 0 erros e 0 ignorados. Inclui 13 casos em MuseTests e o teste da aplicação. |
| Migração e isolamento | Reaplicação e rollback no teste de propriedade inválida, conta padrão, histórico e acesso por proprietário. No Neon, conferência da migração e das contagens acima. |
| Frontend | Instalação de dependências e build Vite concluídos. 2 de 2 testes Node aprovados para CSV brasileiro e OFX com identificador. O JS principal local ficou em 749,60 kB minificado e 221,44 kB com gzip, acima do aviso de 500 kB. |
| Contrato REST | Swagger Parser 12.1.0 validou o documento OpenAPI 3.0.3. O JSON servido foi comparado ao arquivo do repositório. Foram exercitadas com sucesso as 25 combinações de rota e método, com 25 escopos distintos, incluindo as cinco operações originais. |
| Cenário ampliado | 92 requisições com os resultados previstos em cada execução, local e HTTPS no Render. A contagem inclui verificações negativas e rotas do aplicativo, além das operações Muse. |
| CORS | Preflight do login com a origem exata da prévia retornou 200 e a origem permitida. Uma origem externa de teste recebeu 403. O navegador completou as chamadas reais entre Vercel e Render. |
| Interface e PWA | Chromium automatizado local e na prévia autenticada da Vercel. Cadastro, lançamentos, gráficos, cartão, 12 faturas, pagamento, temas, saída e recarga offline aprovados nos fluxos percorridos. |
| Proteção de credenciais | Escopo insuficiente negado, revogação confirmada por 401, sessão encerrada após logout e após troca de senha. Código de recuperação simulado por hash em teste local, consumido uma vez. O envio real permanece indisponível. |

### Auditoria da rodada HTTPS ampliada

| HTTP | Quantidade | O que foi conferido |
|---|---:|---|
| 200 | 44 | Consultas, sessão, edições, aprovações e comandos do aplicativo |
| 201 | 12 | Cadastro, emissão de chaves, criação de recursos e repetição idempotente |
| 202 | 10 | Cinco pedidos sujeitos a confirmação e suas repetições com o mesmo UUID |
| 204 | 3 | Duas revogações e um logout |
| 400 | 4 | PATCH vazio, nulo explícito, tipo e campo desconhecido |
| 401 | 10 | Falta de credencial, tentativa de aprovação com chave do conector e credenciais encerradas |
| 403 | 1 | Chave de consulta sem permissão de edição |
| 404 | 1 | Lançamento inexistente |
| 409 | 6 | UUID com conteúdo diferente e cinco tentativas de aprovar novamente |
| 503 | 1 | Verificação de e-mail sem serviço configurado, limitação confirmada |

### Regras financeiras verificadas

- A correção de categoria preservou os demais campos e o saldo de −R$ 4,68. Marcar a despesa de R$ 363,58 como paga duas vezes deixou o saldo em −R$ 368,26. A transferência entre contas próprias manteve o total.
- A divisão nativa de R$ 4.363,00 produziu quatro parcelas de R$ 363,59 e oito de R$ 363,58. Doze de R$ 363,58 somariam R$ 4.362,96. A diferença de **R$ 0,04** e qualquer edição dos lançamentos reais 8 a 19 continuam condicionadas à autorização. Não houve alteração desses registros reais.
- O pagamento da primeira fatura zerou o aberto do mês e deixou 11 vencimentos. O teste local também rejeitou novo pagamento da mesma fatura e reimportação de referência OFX. Na API, os pedidos de criação e edição de série, pagamento, importação e exclusão exigiram confirmação da sessão.
- Aporte de R$ 250 em uma meta, substituição do limite mensal de R$ 300 por R$ 400 sem duplicação e recorrências de entrada e saída foram verificados. As datas de 31/01, 28/02 e 31/03 de 2027 preservaram o dia original quando possível. A baixa em lote e o saldo final de −R$ 731,85 foram conferidos.

### Evidências da prévia

O navegador conferiu ausência de rolagem horizontal nas telas capturadas. Os testes dos gráficos incluíram legenda, valor em reais ao passar o mouse, filtro de categoria, tabela de valores e abertura dos lançamentos. Os testes de aparência incluíram claro, escuro e automático. O seletor de mês nativo pode seguir o idioma do navegador.

| Tela | Captura da execução |
|---|---|
| Desktop · 1366 × 920 | [Painel](homologacao/dashboard.png) · [Relatórios](homologacao/relatorios.png) · [Faturas](homologacao/faturas.png) |
| Tablet · 768 × 850 | [Painel escuro](homologacao/painel-768.png) |
| Celular · 390 × 850 e 320 × 850 | [Painel a 390](homologacao/painel-390.png) · [Painel a 320](homologacao/painel-320.png) · [Relatórios a 320](homologacao/relatorios-mobile.png) |

O Chromium informou manifesto sem erros e nenhuma falha de instalabilidade. O service worker estava ativo. O teste inspecionou as URLs do cache da aplicação, verificou o logout 204 e recarregou sem rede. A aba ficou sem sessão, painel ou lançamento de teste visível. Isso não cobre instalação real no iOS ou Android, nem todos os estados de atualização e toque.

## Entregas por fase

| Fase e commits | Implementação e testes | Limite ou risco |
|---|---|---|
| 1 · `86b1112`, `62b350c` | PATCH parcial, autorização independente, idempotência e validações. Cenário de categoria e baixa repetida testado na API isolada. | As chaves anteriores mantêm seus escopos. Falta aceite no canal WhatsApp. |
| 2 · `1fee8d3` | Tabelas financeiras, séries, contas, cartões, faturas, transferências, metas, orçamento e importação. Exercitados por Maven, Node e API. | Recorrências mensais até 120 ocorrências. Edição global de série limitada a descrição e categoria. |
| 3 · `59a08b0` | Rotas e escopos do Muse, fila de aprovação e contrato. Testadas aprovação pelo dono, rejeição de chave como aprovador e repetição. | A solicitação vale 24 h. O recibo 202 deve ser acompanhado por nova consulta. |
| 4 · `e7edf97` | Interface Finora, navegação responsiva, gráficos, temas e fluxos de gestão. Quatro larguras verificadas. | Sem auditoria completa de acessibilidade, contrastes e combinações de tela e tema. |
| 5 · `5d08dc8` | Manifesto, ícones, cache estático e experiência offline. Verificações no Chromium. | Se a saída ocorrer sem rede, a revogação no servidor depende de conexão. Instalação física pendente. |
| 6 · `58d6b82` | Remoção do fluxo antigo do WhatsApp e Twilio sem apagar tabelas históricas. Sessões, privacidade e recuperação. Testados limite por janela, consumo único e exclusão confirmada de usuário sintético. | SMTP, revisão LGPD e proteção de tráfego público pendentes. |
| 7 · `89e9820`, `9b9df1d` e este relatório | Correção dos limites inteiros nos formulários, respostas detalhadas do OpenAPI, testes reproduzíveis e evidências. Versão publicada somente na prévia isolada. | Aguardando aceite privado. Riscos externos e de operação descritos a seguir. |

O ensaio de navegador revelou que o mínimo decimal interferia no passo inteiro de dias e quantidades. A correção limita dias de 1 a 31 e quantidades de 1 a 120. O teste de fatura passou a conferir o estado no texto do cartão. A primeira comparação local do JSON detectou uma cópia antiga em `target/classes`. Após atualizar os recursos com Maven, o contrato coincidiu localmente e no Render. As execuções finais passaram.

## Condições antes da abertura ao público

1. **Muse e WhatsApp.** Exercitar o conector externo separado com chave mínima e dados fictícios. A validação HTTP não mede a interpretação de mensagens, fotos, PDF ou áudio pela Meta. Não substituir a chave da homologação anterior.
2. **Identidade e privacidade.** Habilitar entrega de e-mail por meio autorizado e sem custo, validar entrega e recuperação ponta a ponta, exigir verificação para o público e implementar reverificação antes de permitir troca de e-mail. Revisar controlador, bases legais, prazos de retenção, exclusão de recibos e solicitações, termos, política e registros de auditoria. O histórico atual é de eventos, sem versões completas de cada campo.
3. **Operação.** A prévia é protegida pela Vercel, mas a API de laboratório é pública e aceita cadastro. Restringir o cadastro antes de uso com terceiros. Validar o IP observado atrás do proxy, a proteção contra abuso e os limites por cliente. O contador em memória é local à instância. Não houve teste de carga nem auditoria independente de segurança.
4. **Dados e desempenho.** Ensaiar a restauração em outra branch antes de uma migração real. Os scripts SQL reaplicáveis não têm controle de checksum pelo Flyway. Consultas e gráficos carregam histórico na aba. Avaliar paginação e divisão do bundle. A detecção de duplicidade sem identificador e de transferências exige revisão humana. Conferir os dois lados e registrar uma transferência separada.
5. **Dispositivos.** Testar instalação, abertura independente, atualização e toque em Android e iPhone. Validar fluxos de acessibilidade com teclado e leitor de tela. Não há publicação em lojas.

Para repetir as verificações, consulte [Testes](TESTES.md), [Arquitetura](DOCUMENTACAO_TECNICA.md), [Publicação e recuperação](PUBLICACAO.md) e [PWA](../frontend/README.md). Os testes não exigem credenciais reais do usuário.


## Arquivos alterados por fase

O inventário usa o diff de cada fase contra o término da anterior. Um mesmo arquivo pode aparecer em várias fases. A indica inclusão, M alteração e D remoção. Os links levam à revisão que encerrou cada etapa de código ou teste.

<details>
<summary>Fase 1 · 10 arquivos</summary>

[Revisão 62b350c](https://github.com/gabrielvitorprb-eng/assistente-financeiro/commit/62b350c4535258754c625a79724459440154f6a0)

~~~text
M	docs/MUSE.md
M	frontend/src/Settings.jsx
M	src/main/java/com/gabriel/assistentefinanceiro/config/MuseMigration.java
M	src/main/java/com/gabriel/assistentefinanceiro/controller/MuseController.java
M	src/main/java/com/gabriel/assistentefinanceiro/controller/MuseKeysController.java
M	src/main/java/com/gabriel/assistentefinanceiro/service/MuseService.java
A	src/main/java/com/gabriel/assistentefinanceiro/service/TransactionPatch.java
A	src/main/resources/V2__patch.sql
M	src/main/resources/static/openapi.json
M	src/test/java/com/gabriel/assistentefinanceiro/MuseTests.java
~~~

</details>

<details>
<summary>Fase 2 · 14 arquivos</summary>

[Revisão 1fee8d3](https://github.com/gabrielvitorprb-eng/assistente-financeiro/commit/1fee8d3f357f2a0c3a5fc15f33bc9ede26f44245)

~~~text
M	frontend/package-lock.json
M	frontend/package.json
A	frontend/src/utils/import.js
A	frontend/src/utils/import.test.js
M	src/main/java/com/gabriel/assistentefinanceiro/config/DadosIniciaisConfig.java
A	src/main/java/com/gabriel/assistentefinanceiro/controller/FinanceController.java
M	src/main/java/com/gabriel/assistentefinanceiro/exception/GlobalExceptionHandler.java
A	src/main/java/com/gabriel/assistentefinanceiro/service/Finance.java
A	src/main/java/com/gabriel/assistentefinanceiro/service/FinanceViews.java
M	src/main/java/com/gabriel/assistentefinanceiro/service/MuseService.java
A	src/main/java/com/gabriel/assistentefinanceiro/service/Schedule.java
M	src/main/java/com/gabriel/assistentefinanceiro/service/UsuarioService.java
A	src/main/resources/V3__finance.sql
M	src/test/java/com/gabriel/assistentefinanceiro/MuseTests.java
~~~

</details>

<details>
<summary>Fase 3 · 9 arquivos</summary>

[Revisão 59a08b0](https://github.com/gabrielvitorprb-eng/assistente-financeiro/commit/59a08b05c1317d54829ec58159a9f32e0f5c246d)

~~~text
M	frontend/src/Settings.jsx
A	frontend/src/services/scopes.js
M	src/main/java/com/gabriel/assistentefinanceiro/config/Access.java
A	src/main/java/com/gabriel/assistentefinanceiro/config/RequestLimits.java
M	src/main/java/com/gabriel/assistentefinanceiro/controller/MuseController.java
M	src/main/java/com/gabriel/assistentefinanceiro/controller/MuseKeysController.java
M	src/main/resources/V2__patch.sql
M	src/main/resources/static/openapi.json
M	src/test/java/com/gabriel/assistentefinanceiro/MuseTests.java
~~~

</details>

<details>
<summary>Fase 4 · 16 arquivos</summary>

[Revisão e7edf97](https://github.com/gabrielvitorprb-eng/assistente-financeiro/commit/e7edf979c9d189ff35c00d7e9648b2fe186b904d)

~~~text
M	frontend/index.html
A	frontend/public/finora.svg
M	frontend/src/Settings.jsx
A	frontend/src/components/Editor.jsx
A	frontend/src/contexts/Finora.jsx
A	frontend/src/layouts/Navigation.jsx
M	frontend/src/main.jsx
A	frontend/src/pages/Auth.jsx
A	frontend/src/pages/Finance.jsx
A	frontend/src/pages/Reports.jsx
A	frontend/src/services/api.js
M	frontend/src/services/scopes.js
M	frontend/src/styles.css
M	frontend/src/utils/import.js
M	frontend/src/utils/import.test.js
M	src/main/java/com/gabriel/assistentefinanceiro/service/UsuarioService.java
~~~

</details>

<details>
<summary>Fase 5 · 10 arquivos</summary>

[Revisão 5d08dc8](https://github.com/gabrielvitorprb-eng/assistente-financeiro/commit/5d08dc8e2273e181aa76ee42a241a42641b80799)

~~~text
M	frontend/index.html
M	frontend/package.json
A	frontend/public/icon-180.png
A	frontend/public/icon-192.png
A	frontend/public/icon-512.png
A	frontend/public/manifest.webmanifest
A	frontend/shell.mjs
A	frontend/src/hooks/usePwa.js
M	frontend/src/main.jsx
A	frontend/worker.js
~~~

</details>

<details>
<summary>Fase 6 · 37 arquivos</summary>

[Revisão 58d6b82](https://github.com/gabrielvitorprb-eng/assistente-financeiro/commit/58d6b8269d95999e1e639a8f03330f3b1c854cd6)

~~~text
M	README.md
M	docs/DOCUMENTACAO_TECNICA.md
M	docs/MUSE.md
M	docs/PUBLICACAO.md
M	docs/TESTES.md
D	docs/diagramas/banco-de-dados.md
D	docs/diagramas/caso-de-uso.md
D	docs/diagramas/classes.md
D	docs/diagramas/componentes.md
D	docs/diagramas/imagens/banco-de-dados.png
D	docs/diagramas/imagens/caso-de-uso.png
D	docs/diagramas/imagens/classes.png
D	docs/diagramas/imagens/componentes.png
M	frontend/README.md
M	frontend/src/main.jsx
M	frontend/src/pages/Auth.jsx
A	frontend/src/pages/Security.jsx
M	frontend/src/services/api.js
M	pom.xml
M	src/main/java/com/gabriel/assistentefinanceiro/config/Access.java
A	src/main/java/com/gabriel/assistentefinanceiro/controller/SecurityController.java
D	src/main/java/com/gabriel/assistentefinanceiro/controller/WhatsappWebhookController.java
D	src/main/java/com/gabriel/assistentefinanceiro/dto/WhatsAppMensagemRequest.java
D	src/main/java/com/gabriel/assistentefinanceiro/dto/WhatsAppMensagemResponse.java
D	src/main/java/com/gabriel/assistentefinanceiro/enums/IntencaoMensagem.java
D	src/main/java/com/gabriel/assistentefinanceiro/enums/StatusProcessamento.java
D	src/main/java/com/gabriel/assistentefinanceiro/enums/TipoMensagemWhatsapp.java
D	src/main/java/com/gabriel/assistentefinanceiro/model/MensagemWhatsapp.java
D	src/main/java/com/gabriel/assistentefinanceiro/repository/MensagemWhatsappRepository.java
M	src/main/java/com/gabriel/assistentefinanceiro/service/CategoriaService.java
M	src/main/java/com/gabriel/assistentefinanceiro/service/MuseService.java
M	src/main/java/com/gabriel/assistentefinanceiro/service/UsuarioService.java
D	src/main/java/com/gabriel/assistentefinanceiro/service/WhatsappService.java
M	src/main/resources/V3__finance.sql
M	src/main/resources/application-default.properties
M	src/main/resources/application-example.properties
M	src/test/java/com/gabriel/assistentefinanceiro/MuseTests.java
~~~

</details>

<details>
<summary>Fase 7 · 14 arquivos</summary>

[Revisão 9b9df1d](https://github.com/gabrielvitorprb-eng/assistente-financeiro/commit/9b9df1df263cc797857cec309a54c84a277eb35b)

~~~text
A	docs/homologacao/dashboard.png
A	docs/homologacao/faturas.png
A	docs/homologacao/painel-320.png
A	docs/homologacao/painel-390.png
A	docs/homologacao/painel-768.png
A	docs/homologacao/relatorios-mobile.png
A	docs/homologacao/relatorios.png
M	frontend/src/components/Editor.jsx
M	src/main/resources/static/openapi.json
A	tests/homologacao_api.py
A	tests/homologacao_ui.py
M	README.md
M	docs/TESTES.md
A	docs/HOMOLOGACAO_FINORA.md
~~~

</details>
