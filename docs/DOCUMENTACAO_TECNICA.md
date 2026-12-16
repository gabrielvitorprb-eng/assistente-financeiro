# Arquitetura do Finora

O React usa sessão Bearer por aba. O Muse usa X-API-Key e um escopo por método. Access identifica o proprietário a partir da credencial. Nunca aceite o ID do proprietário fornecido pelo conector. Os segredos aleatórios de 256 bits ficam no banco apenas como SHA-256. Senhas usam BCrypt. A API dispensa cookies de sessão, exige cabeçalhos explícitos e restringe CORS à origem configurada. Evite qualquer HTML não confiável, pois um XSS pode capturar a sessão da aba.

## Persistência e saldos

O bootstrap usa a transação de DadosIniciaisConfig, serializada no PostgreSQL. muse.sql cria a estrutura original. V2 amplia a restrição de permissões sem adicionar escopos às chaves existentes. V3 cria as tabelas financeiras e os códigos de e-mail. Os scripts são reaplicáveis, ainda sem controle de checksum do Flyway. Faça uma cópia recuperável antes de executar. O uso de Hibernate update é exclusivo para inicializar um banco de teste vazio.

MuseService calcula saldo consolidado e individual por conta. A conta Principal acolhe lançamentos antigos sem conta explícita. Abertura, movimentos pagos e transferências determinam o disponível. Uma transferência usa uma única linha com origem e destino do mesmo usuário, sem inflar receitas. O dashboard Finora mostra o resultado mensal dos pagamentos e projeta as pendências até o mês escolhido a partir do disponível atual. O patrimônio informado abrange as contas cadastradas. Aportes medem metas e não lançam despesas. Renda e contas fixas do dashboard legado continuam acessíveis pela API anterior, fora dos novos indicadores.

Schedule divide em centavos inteiros, atribui o excedente às primeiras parcelas e limita o dia ao final de cada mês sem deslocar as próximas datas. Compras no dia de fechamento ou depois entram no próximo ciclo. O vencimento é o primeiro dia configurado depois do fechamento. Nenhuma parcela vence como paga automaticamente. Finance liquida apenas as pendências da fatura pelo valor integral esperado dentro da transação. Sem lançamento adicional. O total original da série guarda o valor contratado, mesmo após ajustes individuais. Alterações de série em lote abrangem apenas descrição e categoria.

As recorrências criam de uma a 120 ocorrências mensais. FinanceViews fornece listas para relatórios e planejamento. Os filtros e gráficos operam sobre os registros do usuário carregados na aba. Antes de ampliar volume, paginar consultas e processar agregados no servidor.

## Importação e confirmação

O navegador interpreta CSV e OFX e não envia o arquivo bruto. Revise sinal, conta, categoria e possíveis duplicidades. O servidor rejeita referências bancárias repetidas na mesma conta e origem, dentro de uma transação. Sem referência, semelhanças são alertas e a decisão é humana. Registre transferências identificadas separadamente. O Muse pode interpretar anexos externamente conforme disponibilidade. Não há IA de terceiros contratada pelo aplicativo.

Escritas adicionais usam UUID e recibo por proprietário. Uma operação externa com resposta 202 aguarda aprovação em Muse no aplicativo por até 24 horas. O conector não consegue aprovar pedidos. O Corpo de solicitações pode conter dados pessoais. Não registrar no log. Remover solicitações expiradas e definir retenção dos recibos antes do lançamento. A auditoria atual lista eventos, sem versionamento integral dos campos ou trilha imutável.
