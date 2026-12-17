# Finora web

Com Node 22.12 ou mais recente, execute npm ci, configure VITE_API_URL para a origem da API e execute npm run dev. O ambiente de desenvolvimento sem variável usa o proxy local na porta 8080. Em homologação execute npm run build e sirva dist por HTTPS. Não use npm run dev para validar a instalação.

shell.mjs gera o service worker versionado apenas com os arquivos estáticos do build. Não há gravação offline de operações financeiras. O perfil explica como instalar no Android e iPhone. Uma nova versão aguarda a escolha do usuário antes de atuar nas abas abertas. Ao sair offline a sessão local é removida, mas a revogação remota depende de conexão. Encerre todas as sessões no perfil se necessário.

A versão candidata oferece instalação na entrada e no perfil. O manifesto usa credenciais da mesma origem. Uma página de autenticação ou um arquivo diferente do build é recusado ao preparar o cache. O destino de produção da Vercel exige correspondência entre a origem HTTPS e a política de conexão, com cadastro e recuperação por e-mail ocultos por padrão. Para validar sem publicar, execute `node tests/candidato.mjs` na raiz do repositório.
