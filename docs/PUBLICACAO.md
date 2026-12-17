# Publicação do Assistente Financeiro

Para o ambiente existente, seguir a [sequência da V4](VALIDACAO_V4.md). Reutilizar os serviços já contratados nos planos gratuitos. Os passos de criação abaixo são para ambientes novos.

Use o mesmo commit revisado no frontend e no backend. O login mudou e versões antigas do frontend não enviam o token. Execute a sequência em homologação primeiro. Não coloque dados ou chaves reais em ambientes de prévia.

## 1. Neon

1. Confirme o projeto, a região e o banco. Confira a janela de restauração e crie uma referência de recuperação anterior à mudança. Teste a restauração em ambiente isolado.
2. Para homologação, use uma branch de banco isolada com o schema atual e dados sintéticos ou anonimizados. Para uma base totalmente vazia, inicialize uma vez com `SPRING_JPA_HIBERNATE_DDL_AUTO=update`. Nunca use `create` ou `create-drop` em bancos com dados.
3. No painel **Connect**, obtenha o host direto, o banco e o usuário do ambiente correto. Use TLS e uma função com permissões limitadas ao schema da aplicação. A migração requer acesso para criar tabelas e índices e alterar a tabela de lançamentos. Use credenciais distintas para cada ambiente.
4. Registre quantidades de usuários, categorias e lançamentos e totais por usuário antes da alteração. Confira se o schema da versão anterior existe, com usuários em BCrypt e categorias cadastradas. Se houver senhas antigas em texto puro, contas com senha padrão ou telefones inconsistentes, interrompa a publicação para corrigir ou redefinir essas credenciais. A rotina antiga de reescrita de perfis fica desligada por padrão.
5. Para atualizar um banco da versão anterior, use `SPRING_JPA_HIBERNATE_DDL_AUTO=none`. O script muse.sql e a validação da chave estrangeira composta rodam na mesma transação PostgreSQL. O processo serializa as migrações e limita a espera por bloqueios a cinco segundos. O modo Hibernate update executa DDL separadamente e fica reservado à inicialização da base vazia de teste.
6. Programe uma janela de baixa atividade. A criação de índices e validação das referências podem bloquear operações. O processo cria a conta Principal dos usuários sem padrão e preserva os lançamentos sem conta. Uma referência a conta de outro dono, conta padrão ausente ou erro de DDL aborta a transação. Confirme as contagens, os totais e uma única conta padrão por usuário após a atualização. O saldo bancário considera apenas lançamentos pagos e difere das projeções do dashboard.

## 2. Render

1. Em **New → Web Service**, conecte o repositório, selecione a revisão aprovada e o runtime Docker. Use a raiz do repositório e `./Dockerfile`. Para um serviço existente, confira as mesmas opções em **Settings**. Desative o deploy automático para controlar a publicação.
2. Defina as variáveis abaixo na seção **Environment**. Cadastre segredos somente no painel do serviço. Use uma URL estável da Vercel, reservada no projeto antes de publicar.

| Nome | Valor |
|---|---|
| DATABASE_URL | `jdbc:postgresql://HOST/BANCO?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory` com a cadeia de certificados confiável na imagem. Teste a conexão em homologação. |
| DB_USERNAME | Usuário do Neon |
| DB_PASSWORD | Senha do Neon |
| SPRING_JPA_HIBERNATE_DDL_AUTO | `none` no banco existente |
| FRONTEND_URL | Origem exata da Vercel com HTTPS, sem caminho |

3. O Render fornece PORT. Faça o deploy manual da revisão aprovada. Verifique os logs até a conclusão da inicialização. Use `/openapi.json` para conferir a versão do contrato. Esse arquivo público sozinho não comprova que o banco está operacional.
4. Não registre cabeçalhos de autenticação, senhas ou corpos de requisição de login e emissão de chave. Aplique limites de requisições no proxy de entrada para cadastro, login e emissão de chave. Valide o bloqueio de tentativas excessivas antes de abrir o acesso público.

## 3. Vercel

1. Importe o repositório em **Add New → Project** ou ajuste o projeto existente. Escolha a raiz `frontend`, preset Vite, Node 22.12 ou posterior compatível, instalação `npm ci`, build `npm run build` e saída `dist`.
2. Configure apenas `VITE_API_URL=https://HOST-DO-RENDER`, sem `/api` e sem barra final. Variáveis VITE são públicas. Nunca inclua tokens, chaves ou dados do Neon. Separe os valores de Preview e Production.
3. Gere o build da mesma revisão e promova manualmente após aprovação. Confira se a origem publicada coincide com FRONTEND_URL e se o navegador recebe os cabeçalhos de segurança de frontend/vercel.json. Alterações nas variáveis Vite exigem novo build.
4. Faça novo login. Em **Contas**, crie uma conta de teste e escolha-a em **Lançamentos**. Confirme a seleção após recarregar. Siga o [guia de ativação do Muse](MUSE.md) para emitir uma chave mínima e configurar o cadastro seguro.

## 4. Aceite e recuperação

- Em homologação, confira 401 sem credencial, 403 com chave sem o escopo, consulta de saldo com 200 e 401 após revogação. Teste duas inclusões com mesmo UUID e conteúdo. Devem devolver o mesmo ID e alterar o saldo uma única vez. Um corpo diferente com o mesmo UUID deve retornar 409.
- Confirme CORS, logout, isolamento entre dois usuários e conferência dos valores anteriores. Só publique a revisão aprovada após essas verificações. Nenhuma etapa exige divulgar uma chave no chat.
- Se a migração falhar, suspenda escritas, verifique os logs e a reversão da transação. Não exclua tabelas ou colunas novas. Se a versão apresentar falhas após o commit do banco, mantenha o acesso em manutenção, preserve os novos lançamentos e use o ponto de recuperação em outra branch para reconciliar alterações. Uma versão antiga sem autenticação não deve voltar a ficar exposta. Reative o serviço apenas com backend protegido e frontend compatível.

## Preparação da revisão 2.1

A aplicação existente na nuvem contém registros que devem ser preservados. Não usar a prévia compartilhada para testes de gravação. A revisão exige implantação coordenada. O backend executa migrações ao iniciar, inclusive em um deploy do Render. Não executar esse deploy no banco atual sem autorização, janela e backup restaurável.

### Configuração do candidato

| Configuração | Valor ou procedimento |
|---|---|
| SPRING_PROFILES_ACTIVE | `production` somente no ambiente definitivo aprovado. Para ensaiar a configuração use a mesma variável apontando para banco sintético. |
| SPRING_JPA_HIBERNATE_DDL_AUTO | `none` com schema inicializado. Não usar atualização automática em base com histórico real. |
| FINORA_REGISTRATION | `false` no perfil production. Isso fecha novos cadastros. Só abrir após validação dos controles de abuso e e-mail. |
| FINORA_REQUIRE_VERIFIED | `false` no perfil production. Manter opcional até validar a entrega real e o acesso aos perfis antigos. |
| FINORA_TRUSTED_PROXIES | IPs exatos dos proxies diretamente controlados e comprovados, separados por vírgula, sem espaços. Deixar vazio até verificar a cadeia e a política de substituição de cabeçalhos do provedor. |
| FRONTEND_URL | Endereço HTTPS exato do cliente permitido pelo CORS. |
| VITE_API_URL | Origem HTTPS do Render. Atualizar também connect-src de frontend/vercel.json com a origem do ambiente correspondente, removendo a origem de laboratório ao publicar. |
| VITE_REGISTRATION e VITE_MAIL_ENABLED | `false` na Vercel de produção. Essas opções controlam a interface. A API aplica as restrições independentemente. |
| VITE_PRIVACY_CONTACT | Manter ausente até autorização. Não inserir segredos em nenhuma variável VITE. |
| FINORA_FROM e BREVO_API_KEY | Remetente verificado e chave de API transacional com acesso mínimo no ambiente privado do backend. Nunca adicionar ao Git ou a pedidos de suporte. |

O tráfego do navegador vai diretamente ao Render. Vercel serve arquivos estáticos. Cabeçalhos encaminhados só são considerados se o IP da conexão estiver autorizado. O backend percorre a cadeia da direita para a esquerda. O limite local por IP atua antes da cota compartilhada em PostgreSQL. Por minuto, o limite compartilhado é de 500 chamadas comuns por IP, 320 por usuário e 240 por credencial. Para rotas sensíveis são 30, 12 e 10 por método, respectivamente. Login também tem limite de 10 por endereço e envio de código de 3 por endereço. Os contadores na base usam hashes e limpeza oportunista. A janela fixa pode permitir picos na mudança do minuto. Sem validar o proxy, pessoas diferentes podem compartilhar uma cota. Validar em ambiente isolado com o provedor antes de permitir acesso público.

### E-mail real

Etapa adiada. Não usar endereço de teste, remetente ou chave sem nova autorização do titular.

O transporte preferencial para Render Free é HTTPS na API transacional do Brevo. SMTP exige STARTTLS, verificação de identidade e liberação das portas de saída pelo provedor. A disponibilidade de uma cota gratuita e do remetente precisa ser confirmada pelo dono da conta externa. O backend permite SMTP já autorizado por SPRING_MAIL_HOST, SPRING_MAIL_PORT, SPRING_MAIL_USERNAME, SPRING_MAIL_PASSWORD, SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH e FINORA_FROM. Sem transporte, a API devolve 503. Não existe caixa de saída fictícia.

1. Verifique o remetente e a política de envio, sem ativar plano pago. Configure os segredos apenas no backend de validação. Confirme que o endereço de destino pertence ao testador.
2. Solicite o código de verificação duas vezes. Confirme a entrega e que apenas o mais recente funciona. O código expira em 15 minutos, tem uso único e é armazenado como hash.
3. Solicite recuperação para o perfil verificado. Confirme recebimento, rejeição após uso, encerramento das sessões e revogação das chaves. Não envie o código em conversas.
4. Com a senha atual, solicite mudança para uma segunda caixa autorizada. O endereço anterior deve permanecer válido até confirmação no novo. Confira o novo login e a revogação de sessões e chaves.
5. Não ativar a exigência em usuários reais antes de validar a entrega e definir atendimento a titulares sem acesso à caixa anterior.

### Implantação e reversão

1. Registrar revisão, schemas aplicados, quantidade de usuários, contas, cartões, pedidos, séries e lançamentos, além dos saldos por conta em relatório privado. Não adicionar esses dados ao Git. Conferir recursos gratuitos disponíveis e limites de armazenamento. Impedir escritas durante o corte autorizado.
2. Criar backup do Neon antes de migrar. Ensaiar a restauração em destino de recuperação isolado e restrito, com acesso de leitura para conferência. Não usar a base restaurada como massa de desenvolvimento. Se espaço, janela de retenção ou isolamento não forem suficientes no plano gratuito, interromper o corte.
3. Validar os scripts originais, V2, V3 e V4 e a tabela finora_schema. Uma divergência de SHA-256 interrompe o bootstrap. Criar novas versões para alterações posteriores. Conferir saldos e contagens sem processamento retroativo de solicitações.
4. Implantar somente o SHA aprovado. Monitorar GET /healthz, que exige o registro da V4 e retorna 204 ou 503. Acompanhar falhas 5xx e limites 429 pelos eventos request_failed e X-Request-Id. Não registrar payload, URL com parâmetros, chaves ou códigos. Usar painéis gratuitos do provedor. A retenção de logs e os alertas externos precisam de validação.
5. Se houver falha, suspender escritas. Antes de reverter a aplicação, verificar compatibilidade da versão anterior com os novos escopos e schema. A V2 antiga pode recusar os novos escopos. Não inicializar a versão antiga diretamente no banco atualizado. Restaurar o backup em outro destino, reconciliar as escritas posteriores, exigir autorização para a troca e validar novamente os saldos. Preservar o original e os históricos.
