package com.gabriel.assistentefinanceiro.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import static com.gabriel.assistentefinanceiro.service.MuseService.Problem;

/** Runs inside Finance's owner lock and transaction. Reject ambiguous matches, never guess. */
@Service
@RequiredArgsConstructor
public class Statements {
    private final JdbcTemplate db;
    private final MuseService muse;
    private final tools.jackson.databind.ObjectMapper json;
    private record Choice(long id,String name){}
    private List<Choice> choices(long u,String table){
        return db.query("select id,nome from "+table+" where usuario_id=? and not arquivada for key share",
                (rs,i)->new Choice(rs.getLong(1),rs.getString(2)),u);
    }

    private static void require(boolean test,String reason){
        if(!test) throw new Problem(400,reason,"Revise a linha do extrato.");
    }
    private static String text(JsonNode n,String key,int max){
        var v=n.path(key);
        require(v.isString() && !v.asString().isBlank() && v.asString().length()<=max &&
                v.asString().indexOf(0)<0,"INVALID_"+key);
        return v.asString().strip();
    }
    private long resolve(JsonNode n,String field,List<Choice> choices){
        var id=n.path(field+"Id");
        String name=n.has(field+"Name")?text(n,field+"Name",100):null;
        require(id.isMissingNode() || id.isIntegralNumber() && id.canConvertToLong() && id.asLong()>0,"INVALID_"+field);
        require(!id.isMissingNode() || name!=null,"MISSING_"+field);
        var ids=choices.stream().filter(c->(id.isMissingNode() || c.id==id.asLong())
            && (name==null || name.equalsIgnoreCase(c.name))).toList();
        require(ids.size()==1,"CHECK_"+field);
        return ids.getFirst().id;
    }
    private record Row(long account,long category,String source,String ref,String type,
                       String description,BigDecimal amount,LocalDate day,boolean pending){}
    private Row parse(JsonNode n,List<Choice> accounts,List<Choice> categories){
        require(n.isObject(),"INVALID_ROW");
        String source=text(n,"source",16),type=text(n,"type",10);
        require(Set.of("OFX","CSV","MUSE").contains(source) && Set.of("INCOME","EXPENSE").contains(type),"INVALID_TYPE");
        var value=n.path("amount");
        require(value.isNumber() && value.decimalValue().signum()>0 && value.decimalValue().scale()<=2 &&
                value.decimalValue().precision()-value.decimalValue().scale()<=17,"INVALID_AMOUNT");
        String status=n.has("status")?text(n,"status",10):"PAID";
        require(Set.of("PENDING","PAID").contains(status),"INVALID_STATUS");
        require(!n.has("cardId") && !n.has("installment") && !n.has("seriesId"),"CHECK_INSTALLMENT");
        LocalDate date;
        try {date=LocalDate.parse(text(n,"date",10));}
        catch(java.time.DateTimeException e){throw new Problem(400,"INVALID_DATE","Data inválida.");}
        require(date.getYear()>0 && date.getYear()<10000,"INVALID_DATE");
        return new Row(resolve(n,"account",accounts),resolve(n,"category",categories),
                source,n.has("reference")?text(n,"reference",160):null,type.equals("INCOME")?"ENTRADA":"SAIDA",
                text(n,"description",255),value.decimalValue(),date,status.equals("PENDING"));
    }

    private record Existing(long account,String ref,String type,LocalDate day,BigDecimal amount,String description,boolean series){}
    // One round trip per batch for history. Include originals even when an entry was edited afterwards.
    private List<Existing> history(long u,List<Row> rows){
        return new ArrayList<>(db.query("""
            with incoming as (select * from jsonb_to_recordset(?::jsonb) as x(day date,ref text)),
            candidates as (
            select coalesce(l.conta_id,a.id) conta_id,l.banco_ref,l.tipo,l.data,l.valor,l.descricao,l.serie_id is not null
            from lancamentos l join contas_bancarias a on a.usuario_id=l.usuario_id and a.padrao
            where l.usuario_id=? and (l.data in(select day from incoming) or l.banco_ref in(select ref from incoming))
            union all
            select (original->>'conta_id')::bigint,original->>'banco_ref',original->>'tipo',(original->>'data')::date,
            (original->>'valor')::numeric,original->>'descricao',false
            from linhas_importadas i join solicitacoes s on s.id=i.lote
            where s.usuario_id=? and s.desfeita is null and ((original->>'data')::date in(select day from incoming)
            or original->>'banco_ref' in(select ref from incoming))) select * from candidates
            """,(rs,i)->new Existing(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getObject(4,LocalDate.class),
            rs.getBigDecimal(5),rs.getString(6),rs.getBoolean(7)),
            json.writeValueAsString(rows.stream().filter(Objects::nonNull).toList()),u,u));
    }
    private String conflict(List<Existing> history,Row r){
        String warning=null;
        for(Existing other:history){
            boolean same=other.account==r.account, kind=r.type.equals(other.type);
            boolean sameValue=r.day.equals(other.day) && r.amount.compareTo(other.amount)==0;
            boolean matches=same && kind && sameValue && r.description.equalsIgnoreCase(other.description.strip());
            if(same && r.ref!=null && r.ref.equals(other.ref)) return matches?"DUPLICATE":"REFERENCE_CONFLICT";
            if(!sameValue) continue;
            if(matches && (r.ref==null || other.ref==null)) warning="POSSIBLE_DUPLICATE";
            if(same && kind && other.series) warning="CHECK_INSTALLMENT";
            if(!same && !kind) warning="CHECK_TRANSFER";
        }
        return warning;
    }

    public Map<String,Object> apply(long u,long batch,JsonNode payload, boolean direct) {
        var items=payload.path("items");
        var accounts=choices(u,"contas_bancarias");
        var categories=choices(u,"categorias");
        require(items.isArray() && items.size()>0 && items.size()<=200,"INVALID_BATCH");
        var before=muse.balance(u);
        var issues=new ArrayList<Map<String,Object>>();
        var rows=new ArrayList<Row>();
        var sides=new HashMap<String,Set<Long>>();
        for(int index=0;index<items.size();index++){
            try{
                Row r=parse(items.get(index),accounts,categories);
                rows.add(r);
                sides.computeIfAbsent(side(r,r.type),k->new HashSet<>()).add(r.account);
            } catch(Problem e){
                rows.add(null);
                issues.add(Map.of("line",index+1,"reason",e.code));
            }
        }
        var history=history(u,rows);
        var accepted=new ArrayList<Row>();
        var movements=new HashMap<Long,BigDecimal>();
        int imported=0,skipped=0;
        BigDecimal delta=BigDecimal.ZERO;
        for(int index=0;index<rows.size();index++){
            Row r=rows.get(index);
            if(r==null) continue;
            String reason=conflict(history,r);
            var opposite=side(r,r.type.equals("ENTRADA")?"SAIDA":"ENTRADA");
            if(reason==null && sides.getOrDefault(opposite,Set.of()).stream().anyMatch(id->id!=r.account))
                reason="CHECK_TRANSFER";
            if(reason!=null){
                if(reason.equals("DUPLICATE")) skipped++;
                issues.add(Map.of("line",index+1,"reason",reason));
                continue;
            }
            accepted.add(r);
            history.add(new Existing(r.account,r.ref,r.type,r.day,r.amount,r.description,false));
            if(!r.pending) {
                BigDecimal signed=r.type.equals("SAIDA")?r.amount.negate():r.amount;
                delta=delta.add(signed);
                movements.merge(r.account,signed,BigDecimal::add);
            }
            imported++;
        }
        if(direct && imported==0 && skipped==items.size())
            throw new Problem(409,"DUPLICATE_REFERENCE","Identificador bancário já importado.");
        if(!accepted.isEmpty()) db.update("""
            with added as (
            insert into lancamentos(usuario_id,conta_id,categoria_id,descricao,valor,data,tipo,forma_pagamento,pendente,origem,banco_ref)
            select ?,account,category,description,amount,day,type,'OUTRO',pending,source,ref
            from jsonb_to_recordset(?::jsonb) as x(account bigint,category bigint,description text,amount numeric,day date,
            type text,pending boolean,source text,ref text) returning *)
            insert into linhas_importadas(lote,lancamento,original) select ?,id,to_jsonb(added) from added
            """,u,json.writeValueAsString(accepted),batch);
        var after=muse.balance(u);
        var expected=new HashMap<Long,BigDecimal>();
        before.accounts().forEach(a->expected.put(a.accountId(),a.balance().add(movements.getOrDefault(a.accountId(),BigDecimal.ZERO))));
        if(after.accounts().size()!=expected.size() || after.accounts().stream().anyMatch(a->
            !expected.containsKey(a.accountId()) || a.balance().compareTo(expected.get(a.accountId()))!=0)
            || before.total().add(delta).compareTo(after.total())!=0)
            throw new Problem(409,"BALANCE_CHANGED","Saldo alterado. Confira os movimentos antes de tentar novamente.");
        int errors=items.size()-imported-skipped;
        return Map.of("batchId",batch,"count",imported,"ignored",skipped,"inconsistent",errors,
            "issues",issues,"impact",delta,"status",errors==0?"PROCESSED":"NEEDS_CLARIFICATION");
    }
    private static String side(Row r,String type){return r.day+"/"+r.amount.stripTrailingZeros()+"/"+type;}

    public void undo(long u,long batch){
        if(db.update("""
            update solicitacoes set desfeita=now() where id=? and usuario_id=? and acao='imports'
            and decisao and desfeita is null and exists(select 1 from linhas_importadas where lote=?)
            """,batch,u,batch)!=1) throw new Problem(409,"UNDO_UNAVAILABLE","Importação indisponível.");
        int expected=db.queryForObject("select count(*) from linhas_importadas where lote=?",Integer.class,batch);
        int removed=db.update("""
            delete from lancamentos l using linhas_importadas i where i.lote=? and l.usuario_id=?
            and l.id=i.lancamento and i.original=to_jsonb(l)
            """,batch,u);
        if(expected!=removed) throw new Problem(409,"BATCH_CHANGED","Lote alterado após importar. Nada foi desfeito.");
        db.update("insert into operacoes(usuario_id,acao,recurso,canal) values(?,'Importação desfeita',?,'Finora')",u,batch);
    }
}
