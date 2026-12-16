# Publicação do Assistente Financeiro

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

## Segurança da versão 2

Use um projeto de homologação vazio e a branch feature/finora-v2 com implantação manual. Faça backup antes da migração. O projeto existente e os lançamentos reais não são destino desses scripts. Cadastre FRONTEND_URL com a origem exata da prévia. No Vite use a URL HTTPS do backend sem barra final. A instalação depende de HTTPS e um navegador compatível.

Sem SMTP a verificação e a recuperação retornam 503. Para ativá-las use somente uma conta autorizada sem custo, configure SPRING_MAIL_HOST, SPRING_MAIL_PORT, SPRING_MAIL_USERNAME, SPRING_MAIL_PASSWORD, SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH e FINORA_FROM como variáveis privadas no serviço. STARTTLS é obrigatório. Confirme se o provedor gratuito permite SMTP de saída. Nunca grave as credenciais no Git ou Vite. O cadastro permite testes sem verificação. A recuperação exige e-mail previamente verificado. A troca de e-mail está bloqueada até implementar reverificação. Códigos são de uso único e expiram em 15 minutos. Trocas de senha revogam chaves e sessões.

Não abrir ao público antes de validar SMTP e a entrega, exigir verificação, revisar a privacidade, concluir análise de retenção e confirmar limitação por cliente no proxy. O limitador em memória usa o IP observado pelo servidor, 24 chamadas por minuto por método sensível e 400 para as demais. Reiniciar ou escalar reinicia contadores. Um proxy pode agrupar usuários sob o mesmo IP. Não confie em cabeçalhos de IP enviados pelo cliente.
