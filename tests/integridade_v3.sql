-- Somente leitura. Comparação privada V3 → V4. Execute nas duas bases no mesmo fuso.
-- Compare os resultados em memória. Não publique as assinaturas nem os totais.
with saldos as (
  select a.usuario_id,a.id,a.inicial + coalesce((
    select sum(case when t.destino=a.id then t.valor else -t.valor end)
    from transferencias t where t.usuario_id=a.usuario_id and a.id in (t.origem,t.destino)
  ),0) + coalesce(sum(case when l.tipo='ENTRADA' then l.valor else -l.valor end),0) as saldo
  from contas_bancarias a left join lancamentos l
  on l.usuario_id=a.usuario_id and (l.conta_id=a.id or (l.conta_id is null and a.padrao))
  and not coalesce(l.pendente,false) group by a.id
), conjuntos(nome) as (
  values ('aportes'),
         ('cartoes_credito'),
         ('categorias'),
         ('contas_bancarias'),
         ('contas_fixas'),
         ('email_codes'),
         ('integration_keys'),
         ('integration_receipts'),
         ('lancamentos'),
         ('mensagens_whatsapp'),
         ('metas'),
         ('operacoes'),
         ('orcamentos'),
         ('rendas_mensais'),
         ('series_financeiras'),
         ('simulacoes_compra'),
         ('solicitacoes'),
         ('transferencias'),
         ('usuarios'),
         ('web_sessions'),
         ('saldos')
), registros as (
  select 'aportes' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,meta_id,valor,data from public.aportes) r
  union all
  select 'cartoes_credito' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,dia_fechamento,dia_vencimento,limite,nome,usuario_id from public.cartoes_credito) r
  union all
  select 'categorias' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,cor,nome,usuario_id,icone,arquivada,natureza from public.categorias) r
  union all
  select 'contas_bancarias' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,usuario_id,nome,padrao,inicial,arquivada from public.contas_bancarias) r
  union all
  select 'contas_fixas' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,ativa,descricao,dia_vencimento,valor,usuario_id from public.contas_fixas) r
  union all
  select 'email_codes' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select digest,usuario_id,motivo,expira from public.email_codes) r
  union all
  select 'integration_keys' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select digest,usuario_id,scopes,last_used_at,revoked_at,public_id,created_at from public.integration_keys) r
  union all
  select 'integration_receipts' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select usuario_id,idem_key,fingerprint,response_json from public.integration_receipts) r
  union all
  select 'lancamentos' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,conta_id,data,descricao,forma_pagamento,pendente,tipo,valor,categoria_id,usuario_id,serie_id,numero,origem,banco_ref from public.lancamentos) r
  union all
  select 'mensagens_whatsapp' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,intencao,recebida_em,resposta,status,telefone,texto,tipo_mensagem,usuario_id from public.mensagens_whatsapp) r
  union all
  select 'metas' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,usuario_id,nome,alvo,prazo from public.metas) r
  union all
  select 'operacoes' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,usuario_id,acao,instante,recurso,canal from public.operacoes) r
  union all
  select 'orcamentos' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select usuario_id,categoria_id,mes,valor from public.orcamentos) r
  union all
  select 'rendas_mensais' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,ano,mes,valor,usuario_id from public.rendas_mensais) r
  union all
  select 'series_financeiras' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,usuario_id,cartao_id,compra,primeira,parcelas,total,recorrente from public.series_financeiras) r
  union all
  select 'simulacoes_compra' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,ano_impactado,descricao,forma_pagamento,mes_impactado,quantidade_parcelas,saldo_antes,saldo_depois,saldo_suficiente,valor,usuario_id from public.simulacoes_compra) r
  union all
  select 'solicitacoes' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,usuario_id,acao,dados,criada,decisao from public.solicitacoes) r
  union all
  select 'transferencias' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,usuario_id,origem,destino,valor,data from public.transferencias) r
  union all
  select 'usuarios' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select id,data_criacao,email,nome,senha,telefone,telefone_whatsapp,verificado from public.usuarios) r
  union all
  select 'web_sessions' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select digest,usuario_id,expires_at from public.web_sessions) r
  union all
  select 'saldos' as nome, sha256(convert_to(to_jsonb(r)::text,'UTF8')) as assinatura
  from (select usuario_id,id,saldo from saldos) r
)
select c.nome,count(r.assinatura) as quantidade,
       encode(sha256(coalesce(string_agg(r.assinatura,''::bytea order by r.assinatura),''::bytea)),'hex') as resumo
from conjuntos c left join registros r using(nome) group by c.nome order by c.nome;
