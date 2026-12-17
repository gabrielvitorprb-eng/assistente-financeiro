package com.gabriel.assistentefinanceiro.service;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FinanceViews {
    private final JdbcTemplate db;
    private final MuseService muse;
    private static final String ROWS="""
        select l.id,l.descricao,l.valor,l.data::text as data,l.tipo,l.categoria_id,coalesce(l.conta_id,a.id) conta_id,
        coalesce(l.pendente,false) pendente,l.forma_pagamento,l.origem,l.banco_ref,l.serie_id,l.numero,s.parcelas,s.cartao_id,
        s.total,s.compra::text as compra,s.primeira::text as primeira,s.recorrente
        from lancamentos l join contas_bancarias a on a.usuario_id=l.usuario_id and a.padrao
        left join series_financeiras s on s.id=l.serie_id and s.usuario_id=l.usuario_id where l.usuario_id=?
        """;
    private static final Map<String,String> QUERIES=Map.ofEntries(
        Map.entry("accounts","select id,nome,padrao,inicial,arquivada from contas_bancarias where usuario_id=? order by padrao desc,id"),
        Map.entry("categories","select id,nome,cor,icone,natureza,arquivada from categorias where usuario_id=? order by nome"),
        Map.entry("transactions",ROWS+" order by l.data desc,l.id desc"),
        Map.entry("installments",ROWS+" and s.id is not null order by l.data,l.id"),
        Map.entry("due",ROWS+" and l.pendente order by l.data,l.id"),
        Map.entry("transfers","select id,origem,destino,valor,data::text as data from transferencias where usuario_id=? order by data desc"),
        Map.entry("cards","""
            select c.id,c.nome,c.limite,c.dia_fechamento,c.dia_vencimento,
            c.limite-coalesce(sum(l.valor) filter(where l.pendente),0) disponivel
            from cartoes_credito c left join series_financeiras s on c.id=s.cartao_id and s.usuario_id=c.usuario_id
            left join lancamentos l on l.serie_id=s.id and l.usuario_id=c.usuario_id where c.usuario_id=? group by c.id order by c.id
            """),
        Map.entry("invoices","""
            select s.cartao_id,to_char(l.data,'YYYY-MM') mes,max(l.data)::text vencimento,sum(l.valor) total,
            coalesce(sum(l.valor) filter(where l.pendente),0) aberto from lancamentos l
            join series_financeiras s on s.id=l.serie_id and s.usuario_id=l.usuario_id
            where l.usuario_id=? and s.cartao_id is not null group by 1,2 order by 2
            """),
        Map.entry("goals","select m.id,m.nome,m.alvo,m.prazo::text prazo,coalesce(sum(a.valor),0) salvo from metas m left join aportes a on m.id=a.meta_id where m.usuario_id=? group by m.id"),
        Map.entry("contributions","select a.meta_id,a.valor,a.data::text data from aportes a join metas m on m.id=a.meta_id where m.usuario_id=? order by a.data"),
        Map.entry("budgets","select categoria_id,mes::text mes,valor from orcamentos where usuario_id=?"),
        Map.entry("audit","select acao,canal,instante::text instante,recurso from operacoes where usuario_id=? order by id desc limit 100"),
        Map.entry("requests","select id,acao,criada::text criada,dados::text dados from solicitacoes where usuario_id=? and decisao is null and criada>now()-interval '24 hours'"),
        Map.entry("summary","select to_char(data,'YYYY-MM') mes,tipo,coalesce(pendente,false) pendente,sum(valor) total from lancamentos where usuario_id=? group by 1,2,3 order by 1 desc")
    );
    public Object view(long owner,String key) {
        if(!QUERIES.containsKey(key)) throw new MuseService.Problem(404,"NOT_FOUND","Consulta inválida.");
        return db.queryForList(QUERIES.get(key),owner);
    }
    public Map<String,Object> all(long owner) {
        Map<String,Object> data=new TreeMap<>();
        for(String name:QUERIES.keySet()) if(!Set.of("installments","due","summary").contains(name))
            data.put(name,view(owner,name));
        data.put("balance",muse.balance(owner));
        data.put("preferences",db.queryForMap("select autonomia,muse_ativo,verificado from usuarios where id=?",owner));
        data.put("issues",db.queryForObject("select count(*) from solicitacoes where usuario_id=? and desfeita is null and resultado->>'status'='NEEDS_CLARIFICATION' and resolvida>now()-interval '24 hours'",Integer.class,owner));
        return data;
    }

    public Object activities(long owner,int page,String term,String status) {
        if(page<0 || page>100000 || term.length()>100) throw new MuseService.Problem(400,"INVALID_FILTER","Filtro inválido.");
        return db.queryForList("""
            with activities as (
             select id,acao,canal,to_char(criada at time zone 'UTC','YYYY-MM-DD"T"HH24:MI:SS"Z"') instante,automatica, dados::text dados, revisao::text revisao,
                anterior::text anterior, posterior::text posterior,resultado::text resultado,
                case when desfeita is not null then 'Desfeita' when decisao=false then 'Rejeitada'
                  when resultado->>'status'='NEEDS_CLARIFICATION' then 'Revisar'
                  when decisao then 'Concluída' when criada<=now()-interval '24 hours' then 'Expirada'
                  else 'Pendente' end as estado
             from solicitacoes where usuario_id=?)
            select *,count(*) over() as quantidade from activities
            where (?='' or estado=?) and position(lower(?) in lower(concat(id,' ',acao,' ',dados,' ',revisao)))>0
            order by (estado='Pendente') desc,id desc limit 8 offset ?
            """,owner,status,status,term,page*8);
    }
    public Object export(long u) {
        var data=all(u);
        data.put("keyHistory",db.queryForList("select public_id,scopes::text,created_at,last_used_at,revoked_at from integration_keys where usuario_id=?",u));
        data.put("activities",db.queryForList("select id,acao,dados::text,revisao::text,anterior::text,posterior::text,resultado::text,decisao,criada,resolvida,canal,desfeita from solicitacoes where usuario_id=?",u));
        data.put("audit",db.queryForList("select acao,canal,instante,recurso from operacoes where usuario_id=?",u));
        data.put("consent",db.queryForList("select modo,ativo,instante from preferencias_muse where usuario_id=?",u));
        return data;
    }
}
