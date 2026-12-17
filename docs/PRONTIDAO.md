# Finora 2.0 · Candidato com contrato Muse 2.1

**Parecer técnico — manter o uso restrito a ensaios.** O fluxo autônomo foi comprovado localmente com registros sintéticos. Continuam pendentes a validação do provedor de e-mail, o teste com o conector real, o ensaio de recuperação no Neon, o teste de instalação física e a revisão de privacidade. Não houve implantação definitiva, merge, contratação ou intervenção nos dados pessoais do ambiente existente.

## O que está disponível

| Destino | Situação |
|---|---|
| [Código candidato](https://github.com/gabrielvitorprb-eng/assistente-financeiro/tree/feature/finora-v2) | Branch feature/finora-v2, baseada em 49d2587. |
| [Contrato 2.1.0 da branch](../src/main/resources/static/openapi.json) | 30 operações validadas contra uma instância local. Importar no Muse somente após atualização coordenada da API. |
| [Prévia Vercel existente](https://finora-v2-lab-gv86-gabrielvitorprb-engs-projects.vercel.app/) | Versão anterior, requer acesso autorizado. |
| [API Render existente](https://finora-v2-lab-gv86.onrender.com) e [JSON servido](https://finora-v2-lab-gv86.onrender.com/openapi.json) | Serviço Free com implantação automática desativada. A nova revisão não foi enviada ao serviço. |
| Produção | Nenhum domínio ou ambiente definitivo publicado. Definir aliases estáveis após aprovação e validar os endereços no CORS, CSP e conector. |

Uma implantação do backend executaria a V4 no banco vinculado. Por isso o ensaio usou instâncias locais. Não habilitar a nova interface contra o backend antigo. Os pedidos 11, 12 e 13 e os alegados saldos não foram consultados, aprovados, alterados nem reprocessados. Confirme a situação e os dados de cada pedido antes de qualquer nova ação. Alterar a autonomia nunca aprova retroativamente esses pedidos.

## Como funcionará depois da implantação aprovada

Na tela **Muse** ou em **Perfil → Muse** no celular, selecione o modo. O padrão Inteligente conserva as operações simples diretas. A regra adicional de R$ 1.000 para transferências entre contas próprias é uma decisão de implementação sujeita a revisão. Manual exige decisão em todas as escritas. Autônomo permite importações e demais registros rotineiros. Para elevar a autonomia, o titular confirma o compartilhamento e a senha. A configuração se aplica às chaves já autorizadas dentro dos escopos existentes. Reduzir o modo não exige outra senha. Desativar revoga as chaves.

As solicitações exibem número, horário, situação, origem, valores, impacto, período, contas e avisos. Há busca, filtros, paginação, seleção e edição de linhas antes de decidir um lote. A exclusão solicitada pelo Muse exige confirmação em qualquer modo. A reversão de lote exige a senha atual e falha integralmente caso um lançamento tenha sido editado ou removido. As operações representam registros internos do aplicativo.

O Muse fornece categorias e contas por ID ou nome exato. O Finora confere a propriedade e a consistência. A API informa correspondências ambíguas para o assistente esclarecer pelo WhatsApp. A interpretação de mensagens, anexos e áudios continua a cargo do serviço externo. O Finora não envia mensagens pelo WhatsApp por iniciativa própria. A conciliação interna por conta não constitui consulta a uma instituição financeira.

### Evidências com dados fictícios

[Revisão de lote](homologacao/muse/muse-revisao.png) · [Atividade automática](homologacao/muse/muse-automatico.png) · [Tablet](homologacao/muse/muse-768.png) · [Celular 390](homologacao/muse/muse-390.png) · [Celular 320](homologacao/muse/muse-320.png)

## Validação reproduzível

| Verificação | Evidência |
|---|---|
| Regressão e migração | 14 testes Java anteriores passaram antes e após a primeira migração. A rodada final com Java 21 e Spring Boot 4.0.10 passou em 18 testes, sem erros, falhas ou ignorados. |
| Backup e restauração | PostgreSQL 19 sintético parado, cópia física antes da V4 e restauração em outra instância local. Contagens e totais por perfil foram idênticos. Os 16 perfis originais permaneceram consistentes após a atualização. Não houve cópia de extratos reais. |
| API local | 147 chamadas no roteiro de contrato e autonomia, incluindo respostas negativas previstas. Todos os 30 métodos foram exercitados com sucesso. Swagger Parser validou OpenAPI 3.0.3. |
| Autonomia e volume | 200 + 200 + 59 saídas fictícias de R$ 1,00, sem decisão no aplicativo. Houve 459 novas linhas e redução exata de R$ 459,00. Repetir o UUID devolveu o recibo. Outros 459 itens com UUIDs novos foram ignorados pelas referências. Dois pedidos anteriores ao modo Autônomo ficaram pendentes até rejeição explícita do teste. |
| Erros, histórico e reversão | Lote misto com 2 aceitos, 1 repetido e 3 inconsistentes. Uma linha paga e uma pendente geraram impacto de apenas −R$ 1,00. Reversão de 59 itens, recusa da segunda reversão e reprocessamento com UUID novo. A tentativa de desfazer outro lote com uma linha alterada falhou sem remoção parcial. |
| Autorização | Chave sem escopo recusada, chave do Muse impedida de definir autonomia, titular diferente impedido de consultar ou reverter lote de outro usuário. Verificação de expiração do pedido, histórico de edição, revogação de sessão e de credenciais. |
| Perfil restrito local | Duas instâncias no mesmo PostgreSQL sintético. Perfil production negou cadastro e acesso financeiro sem verificação, manteve a rota de segurança, bloqueou corpo excessivo com 413 e limitou login com 429 e Retry-After. CORS recusou origem estranha. Saúde 204 com identificador da requisição. |
| E-mail | 503 sem configuração. Testes transacionais com hashes de teste validaram expiração, consumo único, troca de endereço e revogação. Entrega e recebimento reais não executados. |
| Frontend | Instalação limpa pelo lockfile, build Vite e 2 testes Node de CSV e OFX aprovados. JS principal local de 759,27 kB minificado, 224,67 kB comprimido. O aviso de tamanho permanece. |
| Chromium | Desktop 1366, tablet 768, celular 390 e 320. Revisão de 12 linhas com edição, seleção de 11 e aprovação. Busca por texto corrigido, paginação, ativação autenticada de Autônomo e importação seguinte sem pedido. Senhas ocultas por padrão e controle de visibilidade em login, cadastro, confirmação, recuperação, troca e emissão de chave. Temas, gráficos, faturas, logout e recarga offline verificados. |
| Atualização PWA | Manifesto, instalação elegível no Chromium, ícones, cache de recursos estáticos, detecção de nova versão, aceite, recarga e descarte do cache anterior. Sem conteúdo privado acessível na recarga testada após logout. |
| WebKit 26.5 | Emulação com toque a 390 × 844. Cadastro, visibilidade de senha, manifesto, ícones, service worker, temas, Muse e logout passaram. Não é prova de instalação no Safari de um aparelho real. |
| Prévia protegida | Sem autenticação, a Vercel devolveu 302 na raiz, manifesto, ícone e service worker. Essa exigência pode impedir instalação ou atualização fora da sessão. A proteção foi preservada. |

Durante os ensaios, a busca inicialmente não localizava o texto corrigido de um lote. A consulta passou a incluir a revisão. A cota de login retornava 429 sem indicar o prazo. O cabeçalho foi incluído e o teste repetido com sucesso. Uma opção de enumeração incompatível com o Jackson 3 foi substituída por validação explícita dos modos.

## Segurança e privacidade

- O npm audit inicial indicou três alertas altos e um crítico. Após atualizar o lockfile, a consulta indicou zero. O OSV não devolveu alertas para os 76 componentes Maven identificados no JAR. O Gitleaks examinou o histórico Git disponível sem relatar segredos. Essas verificações não demonstram ausência de vulnerabilidades.
- Limites de corpo, cadastro opcional, exigência de verificação no perfil restrito, cotas por IP, usuário, credencial e endereço, registros sem payload, hash das chaves, consentimento documentado e revogação foram implementados ou reforçados. A configuração de proxy depende de teste na infraestrutura real.
- A autenticação usa cabeçalhos explícitos, sem cookie financeiro automático. O código revisado usa parâmetros SQL e nomes de tabela de listas internas. A interface usa textos escapados pelo React, CSP restrita e rejeição de arquivos inesperados. Revisar também os endpoints legados, a proteção contra XSS e a dependência do armazenamento da sessão na aba antes de ampliar o acesso. Não houve auditoria independente.
- O telefone, nome e e-mail identificam a conta. O backend e o Neon recebem os registros financeiros. A Vercel distribui o cliente. O provedor de e-mail recebe o endereço e o código. Ao usar o Muse, mensagens, documentos enviados pelo usuário e respostas autorizadas podem ser tratados pela Meta conforme as políticas externas. Não enviar credenciais ao assistente.
- Perfil permite exportação, encerramento de sessões e exclusão com senha e frase de confirmação. A exclusão com histórico legado pode exigir análise separada. O registro de preferências guarda escolhas de autonomia e desativação. Há uma opção de contato configurável. Ainda falta o canal aprovado.
- O prazo de uso dos códigos é de 15 minutos, das sessões de 12 horas e dos pedidos de 24 horas. Expiração não significa exclusão. A V4 preserva histórico, payloads e recibos. Definir com o controlador prazos de retenção, descarte, atendimento ao titular, bases legais, transferência internacional, incidentes e exclusão em backups. Não executar limpeza financeira automática. Não há declaração de conformidade integral com a LGPD.

## Bloqueios e limites gratuitos

| Dependência | Próximo critério de aceite |
|---|---|
| E-mail | Autorizar remetente gratuito e validar o ciclo completo em caixas reais. Não ativar verificação obrigatória sobre perfis pessoais sem assegurar acesso. |
| Neon Free | Verificar espaço, computação, conexões, janela de recuperação e custo de snapshots e históricos em JSON. Validar o backup real em destino restrito somente com autorização. Uma cópia no mesmo provedor não elimina o risco de perda da conta. |
| Render Free | Considerar inatividade, partida a frio, memória, disponibilidade, tráfego e restrições de SMTP. Validar cadeia de proxies, limites compartilhados e tempo de processamento com a latência do Neon. A API HTTPS de e-mail evita depender de uma porta SMTP aberta. |
| Vercel Hobby | Confirmar elegibilidade para uso pessoal e não comercial. Validar os limites de tráfego e builds, domínios, CSP e instalação sob autenticação. Não usar link temporário como endereço permanente. |
| Muse e aparelhos | Validar a nova especificação em conector separado com dados fictícios. Conferir perguntas sobre ambiguidades, reenvios, anexos, instalação Android e iPhone, abertura independente e atualização em aparelho físico. |
| Segurança e operação | Não há teste de carga que estabeleça número seguro de usuários. O extrato completo ainda é carregado na aba. Verificar consumo real e monitoramento, concluir revisão jurídica e obter autorização antes de migrar dados, fazer merge ou publicar. |

## Histórico e guias

- `878d8f3` implementa a política, importações, migrações, controles de acesso, e-mail e OpenAPI.
- `c2cb450` atualiza o painel Muse, as senhas, a privacidade, as dependências e o PWA.
- `d5b4fda` registra testes automatizados e evidências visuais.
- Este relatório e os guias foram separados do código executável.

[Configuração e instruções para o Muse](MUSE.md) · [Roteiros de teste](TESTES.md) · [Publicação, e-mail e rollback](PUBLICACAO.md) · [Arquitetura](DOCUMENTACAO_TECNICA.md) · [Homologação anterior](HOMOLOGACAO_FINORA.md)
