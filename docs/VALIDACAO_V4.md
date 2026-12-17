# Finora 2.0 · Ensaio da migração V4 e preparação do Muse 2.1.0

**17 de dezembro de 2026 · Parecer técnico** — A migração preservou o conteúdo conferido em uma restauração do banco atual. A versão candidata continua na branch `feature/finora-v2`. A abertura pública permanece pendente. A decisão sobre uma atualização de uso pessoal deve considerar a ausência de recuperação por e-mail e os testes externos que faltam.

## Conta e recuperação do banco

O banco em uso fica em uma branch filha no Neon Free. O ensaio usou uma cópia pontual nativa do Neon sem servidor de acesso. O ponto foi criado em **17/12/2026 às 03h53min22s UTC**, equivalente a 00h53min22s de Brasília. Os snapshots manuais do Neon são restritos às branches raiz. A cópia permanece no mesmo projeto e depende da segurança e da disponibilidade desta conta Neon. Um administrador autorizado pode associar um servidor à cópia. Ela não é um arquivo externo, imutável ou independente do provedor.

1. Consultas de leitura calcularam, dentro do PostgreSQL, a quantidade e um resumo SHA-256 das linhas de cada tabela antiga. O [SQL de conferência](../tests/integridade_v3.sql) considera todas as colunas pré-existentes, inclusive os campos de autenticação, e preserva multiplicidades. A comparação adicional recalcula os saldos por titular e conta com saldo inicial, transferências, lançamentos liquidados e a regra de conta padrão.
2. Uma segunda branch foi restaurada a partir do backup no mesmo ponto de log. Nenhuma aplicação, integração ou domínio foi ligado ao ensaio. A comunicação ocorreu pelo conector do Neon. O projeto listou um membro. Os registros financeiros e os resumos privados não integram o repositório.
3. As **21 comparações** coincidiram antes e depois da migração. Aplicamos na restauração, em uma transação, os SQL do repositório na ordem do bootstrap, com o papel da aplicação, bloqueio consultivo e conferência de branch. Foram registrados os quatro SHA-256 de muse.sql, V2, V3 e V4. O fluxo legado permaneceu desligado. A execução integral pelo JAR foi testada separadamente com PostgreSQL fictício.
4. O ensaio terminou com 24 tabelas, quatro assinaturas corretas, zero restrições pendentes de validação e zero linhas de importação geradas. Os perfis mantiveram identificação e hashes de senha. A V4 iniciou em modo Inteligente. Os registros das solicitações antigas, inclusive suas decisões, mantiveram o conteúdo. Nenhuma solicitação foi aprovada ou reenviada.
5. Uma leitura final da origem coincidiu com a inicial. O servidor temporário do ensaio foi removido e a cópia temporária migrada foi descartada. A origem e o backup pré-V4 continuam disponíveis. O backup está sem endpoint e sem expiração programada. Revisar retenção e uso de espaço depois da atualização.

O resultado vale para o instante conferido. **Não restaurar esse ponto sobre a base ativa**. Lançamentos posteriores precisam ser preservados. A atualização deve usar o banco atual, sem recadastro, recarga de extratos ou criação de cópias dos perfis. Uma nova origem web não herda a sessão de outra origem e pode exigir login com as credenciais atuais. Não houve login em uma conta pessoal.

## Aplicativo e segurança

- A verificação de e-mail ficou opcional. O perfil de produção fecha novos cadastros. O ensaio usando a mesma conta sintética nas duas instâncias mostrou a mesma identidade e os mesmos dados após o login sem verificação.
- O pedido de recuperação, quando habilitado, usa uma fila limitada em memória. A consulta do perfil e a chamada ao provedor ocorrem fora da resposta pública, reduzindo a possibilidade de descobrir se uma conta existe. A resposta não comprova entrega. A fila pode se perder se o processo for reiniciado. O código é de uso único, expira em 15 minutos e precisa corresponder ao endereço vigente. Códigos antigos sem destino devem ser solicitados novamente.
- Nenhum e-mail foi enviado. Os testes substituíram o transporte HTTP em memória. Chaves, remetente e contato público seguem sem configuração. Não ativar a verificação obrigatória enquanto a entrega e o acesso às caixas dos titulares não forem validados.
- A aba guarda apenas o token e o ID do perfil. O cliente reduz as sessões antigas a esse formato e busca o perfil na API autenticada. A perda de conexão limpa a exibição financeira. A reconexão exige revalidação. Sair offline remove a sessão local, sem garantia de revogação remota até o servidor receber a solicitação ou a sessão expirar.
- O PWA oferece instalação na entrada e no perfil, usa credenciais no manifesto da mesma origem e confere a integridade dos arquivos do build. Rejeita redirecionamentos e conteúdo divergente. As rotas privadas ficam fora do cache. O acesso protegido da prévia continua ativo e pode impedir a instalação em dispositivos físicos.
- Os gráficos passaram a carregar sob demanda. O JavaScript de entrada caiu de 760,51 kB para 287,01 kB, ou 93,04 kB com gzip. O módulo de gráficos tem 476,41 kB e integra o pré-cache estático. A redução é do código inicial a interpretar, não do total de bytes do primeiro pré-cache. O agrupamento por categoria, conta e cartão percorre os movimentos uma vez por agrupamento.
- Após oito segundos de espera, o login explica a possível inicialização do servidor. Uma falha de rede não repete comandos. O painel permite repetir a leitura sem apagar a sessão.

## Evidências da rodada

| Verificação | Resultado |
|---|---|
| Java 21 com PostgreSQL isolado | 20 testes aprovados, sem falhas ou testes ignorados. Incluem reenvio, expiração, uso único, provedor simulado com falha, revogação, troca de endereço e senha. |
| API e Muse | 147 chamadas locais. 30 operações, permissões, separação por titular, modos, idempotência e tratamento de pendências. |
| Importações fictícias | 200 + 200 + 59 aceitas em modo Autônomo. 459 repetições ignoradas. Reversão de 59, reprocessamento e recusa de reversão parcial em lote editado. |
| Perfil restrito | Login anterior preservado, cadastro fechado, sem transporte 503, acesso anônimo 401, corpo excessivo 413, excesso de tentativas 429, CORS e saúde 204. |
| Chromium e WebKit | Login, senhas, gráficos, faturas, temas, Muse, manifesto, ícones e saída. Chromium em 1366, 768, 390 e 320 px. WebKit com toque emulado a 390 px. |
| PWA e conexão | Sem erros de instalação no Chromium local. Atualização aceita e cache trocado. Recusa de redirecionamento e arquivo adulterado. Recarga de sessão antiga, revogação offline e login lento sem reenvio aprovados. |
| Contrato e build | 2 testes Node de CSV e OFX. Swagger Parser validou OpenAPI 3.0.3 com versão de API 2.1.0. Build restrito passou e recusou quatro configurações indevidas. |
| Dependências e segredos | npm audit sem alertas, OSV sem alertas nos 76 componentes Java consultados e Gitleaks sem achados no histórico verificado. São verificações pontuais. |

## Endereços e sequência de atualização

| Uso | Destino |
|---|---|
| [Prévia atual protegida](https://finora-v2-lab-gv86-gabrielvitorprb-engs-projects.vercel.app/) | Mantida na revisão anterior. Sem autenticação, raiz, manifesto, ícone e worker responderam 302. |
| Aplicativo futuro | `https://finora-v2-lab-gv86.vercel.app` é o domínio verificado do projeto. Não usar para transações até promover e conferir o build aprovado. |
| [API existente](https://finora-v2-lab-gv86.onrender.com) | Render Free, revisão 89e9820, implantação automática desligada. Manter o host após o corte. |
| [JSON servido](https://finora-v2-lab-gv86.onrender.com/openapi.json) | 2.0.0 com 25 operações. A primeira tentativa excedeu 100 s. A seguinte respondeu 200 em cerca de 50 s. |
| Conector futuro | Base `https://finora-v2-lab-gv86.onrender.com/api/integrations/v1`. O mesmo endereço do JSON deve passar a informar 2.1.0 e 30 operações. |

1. Antes de qualquer publicação obter aprovação para o SHA exato e a janela. Manter o merge separado. Não alterar as variáveis do Render antecipadamente, pois a gravação pode iniciar um deploy. Impedir gravações concorrentes na janela aprovada, conferir cotas gratuitas, criar um ponto novo e repetir a verificação privada da origem e da restauração.
2. Executar `node tests/candidato.mjs` após instalar as dependências do frontend. O teste não publica nada. Constrói em diretório temporário e gera `target/finora/muse-2.1.0.json` com URL absoluta. O contrato servido pela API usa um caminho relativo equivalente.
3. Reutilizar os serviços existentes e o banco ativo. No Render, preservar os segredos e usar `SPRING_PROFILES_ACTIVE=production`, `SPRING_JPA_HIBERNATE_DDL_AUTO=none`, `FINORA_REGISTRATION=false`, `FINORA_REQUIRE_VERIFIED=false` e `FRONTEND_URL=https://finora-v2-lab-gv86.vercel.app`. Não habilitar migração legada. Implantar manualmente a revisão aprovada. Conferir saúde 204, quatro assinaturas, saldos, autenticação, contrato e CORS antes de abrir o tráfego.
4. Na Vercel usar a mesma revisão, raiz frontend, build de produção, `VITE_API_URL=https://finora-v2-lab-gv86.onrender.com`, `VITE_REGISTRATION=false` e `VITE_MAIL_ENABLED=false`. Não definir contato público nem segredos no cliente. Promover somente o build aprovado e validar CSP, login e atualização do PWA. Preservar as proteções das prévias.
5. Em caso de divergência interromper a atualização e as escritas. Preservar a origem e reconciliar alterações posteriores antes de qualquer troca de banco. Não iniciar um backend antigo sobre a V4 sem verificar compatibilidade. Ver [plano de reversão](PUBLICACAO.md).
6. Somente após a conferência do contrato atualizar o Muse em conector separado. Usar chave no cabeçalho X-API-Key, começar com leitura e conceder apenas os escopos necessários. Confirmar ambiguidades pelo WhatsApp e respeitar respostas 202. Nunca reenviar os pedidos antigos. Seguir o [roteiro do Muse](MUSE.md).

## O que ainda exige decisão ou acesso

- Brevo adiado por decisão do titular. Testar entrega real apenas após escolha do remetente e autorização expressa de uma caixa de teste. Não publicar contato de privacidade.
- Testar instalação e atualização em Android e iPhone físicos e validar o conector externo com dados fictícios. O ensaio local não comprova o funcionamento do WhatsApp ou do serviço da Meta.
- Definir controlador, base legal, retenção de históricos e backups, transferências internacionais e canal para titulares antes da abertura pública. Não há declaração de conformidade integral com a LGPD.
- Verificar limites do Neon, latência e proxies do Render e elegibilidade do Hobby para uso pessoal. Não foi estabelecida capacidade de usuários simultâneos. Nenhum plano pago foi contratado.
- A atualização em uso pessoal e a abertura pública dependem de aprovação. Este ensaio não autoriza publicação, merge, rotação de credenciais ou importações.
