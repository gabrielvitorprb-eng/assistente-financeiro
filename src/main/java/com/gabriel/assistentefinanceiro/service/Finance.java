package com.gabriel.assistentefinanceiro.service;

import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.gabriel.assistentefinanceiro.config.Access;
import static com.gabriel.assistentefinanceiro.service.MuseService.Problem;

@Service
@RequiredArgsConstructor
@Transactional
public class Finance {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final BankAccounts accounts;
    private final MuseService muse;

    private static void check(boolean ok) {
        if (!ok) throw new Problem(400,"INVALID_REQUEST","Confira os dados e as datas.");
    }

    private record Fields(JsonNode body) {
        String text(String key,int max) {
            var n=body.path(key);
            check(n.isString() && !n.asString().isBlank() && n.asString().length()<=max && !n.asString().contains("\0"));
            return n.asString().strip();
        }
        long id(String key) {
            var n=body.path(key);
            check(n.isIntegralNumber() && n.canConvertToLong() && n.asLong()>0);
            return n.asLong();
        }
        int count(String key,int max) {
            long n=id(key);
            check(n<=max);
            return (int)n;
        }
        BigDecimal money(String key) {
            var n=body.path(key);
            check(n.isNumber());
            var x=n.decimalValue();
            check(x.signum()>0 && x.scale()<=2 && x.precision()-x.scale()<=17);
            return x;
        }
        LocalDate date(String key) {
            try { return LocalDate.parse(text(key,10)); }
            catch(DateTimeException e){ throw new Problem(400,"INVALID_REQUEST","Data inválida."); }
        }
    }

    private void owned(long user,String table,long id) {
        // Table names come exclusively from constants below.
        if(db.queryForList("select id from "+table+" where usuario_id=? and id=? for update",user,id).isEmpty())
            throw new Problem(404,"NOT_FOUND","Registro indisponível.");
    }
    private long insert(String sql,Object... values) {
        return db.queryForObject(sql+" returning id",Long.class,values);
    }
    private final Statements statements;
    private static final Set<String> RISK=Set.of("imports","invoice-pay","installments","series-update","recurrences");
    private static final Set<String> SESSION_ONLY=Set.of("approve","reject","batch","archive-account","archive-category");

    public Object reply(Object result,int normal){
        boolean pending="AWAITING_CONFIRMATION".equals(json.valueToTree(result).path("status").asString(""));
        return org.springframework.http.ResponseEntity.status(pending?202:normal).body(result);
    }

    public Object createTransaction(long u, UUID key,MuseService.Creation request){
        var body=json.valueToTree(request);
        return reply(dispatch(u,"entry",body,key,true,Access.digest(json.writeValueAsString(request))),201);
    }
    public Object patchTransaction(long u,long id,byte[] raw,UUID key){
        var change=TransactionPatch.parse(raw);
        check(id>0);
        var body=json.createObjectNode().put("id",id);
        body.set("changes",json.readTree(raw));
        return reply(dispatch(u,"patch",body,key==null?UUID.randomUUID():key,true,
                Access.digest("PATCH/"+id+"/"+json.writeValueAsString(change))),200);
    }

    public Object run(long u,String action,JsonNode body,UUID key,boolean external) {
        check(external?!SESSION_ONLY.contains(action):!Set.of("entry","patch","delete").contains(action));
        return dispatch(u,action,body,key,external,Access.digest(action+"/"+external+"/"+body));
    }
    private Object dispatch(long u,String action,JsonNode body,UUID key,boolean external,String fingerprint){
        check(body!=null && body.isObject() && key!=null);
        var user=db.queryForMap("select autonomia,muse_ativo from usuarios where id=? for update",u);
        if(external && !Boolean.TRUE.equals(user.get("muse_ativo"))) throw new Problem(403,"DISABLED","Muse desativado.");
        String mode=(String)user.get("autonomia");
        var saved=db.queryForList("select fingerprint,response_json from integration_receipts where usuario_id=? and idem_key=?",u,key);
        if(!saved.isEmpty()) {
            if(!saved.getFirst().get("fingerprint").equals(fingerprint))
                throw new Problem(409,"IDEMPOTENCY_CONFLICT","UUID já utilizado.");
            return json.readTree((String)saved.getFirst().get("response_json"));
        }
        if(external && action.equals("patch") && db.queryForList(
                "select id from lancamentos where usuario_id=? and id=?",u,new Fields(body).id("id")).isEmpty())
            throw new Problem(404,"TRANSACTION_NOT_FOUND","Lançamento não encontrado.");
        if(action.equals("imports")) check(body.path("items").isArray() && body.path("items").size()>0 && body.path("items").size()<=200);
        boolean pending=external && (action.equals("delete") || "MANUAL".equals(mode)
            || ("SMART".equals(mode) && (RISK.contains(action) ||
                (action.equals("transfers") && new Fields(body).money("amount").compareTo(BigDecimal.valueOf(1000))>0))));
        Object result;
        Long request=null;
        if(external || action.equals("imports")){
            request=insert("insert into solicitacoes(usuario_id,acao,dados,automatica,canal) values(?,?,?::jsonb,?,?)",
                    u,action,json.writeValueAsString(body),external && !pending,external?"Muse":"Finora");
            if(pending) result=Map.of("requestId",request,"status","AWAITING_CONFIRMATION");
            else result=complete(u,request,action,body,!external);
        }else result=execute(u,action,new Fields(body));
        db.update("insert into operacoes(usuario_id,acao,canal,recurso) values(?,?,?,?)",u,action,external?"Muse":"Finora",request);
        db.update("insert into integration_receipts values(?,?,?,?)",u,key,fingerprint,json.writeValueAsString(result));
        return result;
    }

    private String snapshot(long u,String action,JsonNode body){
        String table=switch(action){
            case "delete","patch","series-update","invoice-pay" -> "lancamentos";
            case "category-update" -> "categorias";
            case "card-update" -> "cartoes_credito";
            case "goal-update" -> "metas";
            case "budgets" -> "orcamentos";
            default -> null;
        };
        if(table==null) return null;
        var f=new Fields(body);
        if(action.equals("invoice-pay"))
            return db.queryForObject("""
                select jsonb_agg(to_jsonb(t) order by t.id)::text from lancamentos t join series_financeiras s
                on s.id=t.serie_id where t.usuario_id=? and s.cartao_id=? and date_trunc('month',t.data)=date_trunc('month',?::date)
                """,String.class,u,f.id("cardId"),f.date("date"));
        if(action.equals("budgets"))
            return db.queryForObject("select jsonb_agg(to_jsonb(t))::text from orcamentos t where usuario_id=? and categoria_id=? and mes=?",
                    String.class,u,f.id("categoryId"),f.date("date").withDayOfMonth(1));
        String field=action.equals("series-update")?"serie_id":"id";
        return db.queryForObject("select jsonb_agg(to_jsonb(t) order by id)::text from "+table+
                " t where usuario_id=? and "+field+"=?",String.class,u,f.id("id"));
    }

    private Object complete(long u,long request,String action,JsonNode body,boolean direct){
        var before=snapshot(u,action,body);
        Object result=action.equals("imports")?statements.apply(u,request,body,direct):
                execute(u,action,new Fields(body));
        db.update("""
            update solicitacoes set decisao=true,resolvida=now(),resultado=?::jsonb,anterior=?::jsonb,posterior=?::jsonb
            where id=? and usuario_id=?
            """,json.writeValueAsString(result),before,snapshot(u,action,body),request,u);
        return result;
    }

    private Object execute(long u,String action,Fields f) {
        var b=f.body();
        switch(action) {
            case "entry" -> {return muse.create(u,UUID.randomUUID(),json.treeToValue(b,MuseService.Creation.class));}
            case "patch" -> {return muse.patch(u,f.id("id"),TransactionPatch.parse(json.writeValueAsBytes(b.path("changes"))),null);}
            case "goal-update" -> {
                owned(u,"metas",f.id("id"));
                db.update("update metas set nome=?,alvo=?,prazo=? where usuario_id=? and id=?",f.text("name",120),
                    f.money("amount"),f.date("date"),u,f.id("id"));
            }
            case "approve","reject" -> {
                var rows=db.queryForList("""
                    update solicitacoes set decisao=?,resolvida=now() where id=? and usuario_id=? and decisao is null
                    and criada>now()-interval '24 hours' returning acao,dados::text as payload
                    """,action.equals("approve"),f.id("id"),u);
                if(rows.isEmpty()) throw new Problem(409,"REQUEST_CLOSED","Pedido encerrado.");
                if(action.equals("approve")) {
                    var row=rows.getFirst();
                    String operation=(String)row.get("acao");
                    var payload=json.readTree((String)row.get("payload"));
                    if(b.has("items")){
                        check(operation.equals("imports") && b.get("items").isArray() && b.get("items").size()>0 &&
                                b.get("items").size()<=payload.path("items").size());
                        db.update("update solicitacoes set revisao=?::jsonb where usuario_id=? and id=?",b.toString(),u,f.id("id"));
                        payload=b;
                    }
                    return complete(u,f.id("id"),operation,payload,false);
                }
            }
            case "accounts" -> {
                var account=accounts.create(u,f.text("name",100));
                if(b.has("opening") && !b.path("opening").isNumber()) check(false);
                if(b.has("opening") && b.get("opening").decimalValue().signum()!=0)
                    db.update("update contas_bancarias set inicial=? where id=?",f.money("opening"),account.id());
                return account;
            }
            case "archive-account" -> {
                owned(u,"contas_bancarias",f.id("id"));
                check(db.update("update contas_bancarias set arquivada=true where id=? and not padrao",f.id("id"))==1);
            }
            case "transfers" -> {
                long from=f.id("fromAccountId"),to=f.id("toAccountId");
                check(from!=to);
                owned(u,"contas_bancarias",from);
                owned(u,"contas_bancarias",to);
                return Map.of("id",insert("insert into transferencias(usuario_id,origem,destino,valor,data) values(?,?,?,?,?)",
                        u,from,to,f.money("amount"),f.date("date")));
            }
            case "cards","card-update" -> {
                String name=f.text("name",100);
                var limit=f.money("limit");
                int close=f.count("closingDay",31), due=f.count("dueDay",31);
                if(action.equals("cards")) return Map.of("id",insert("""
                    insert into cartoes_credito(usuario_id,nome,limite,dia_fechamento,dia_vencimento) values(?,?,?,?,?)
                    """,u,name,limit,close,due));
                owned(u,"cartoes_credito",f.id("id"));
                db.update("update cartoes_credito set nome=?,limite=?,dia_fechamento=?,dia_vencimento=? where id=?",
                        name,limit,close,due,f.id("id"));
            }
            case "goals" -> {
                return Map.of("id",insert("insert into metas(usuario_id,nome,alvo,prazo) values(?,?,?,?)",
                        u,f.text("name",120),f.money("amount"),f.date("date")));
            }
            case "contributions" -> {
                owned(u,"metas",f.id("id"));
                db.update("insert into aportes(meta_id,valor,data) values(?,?,?)",f.id("id"),f.money("amount"),f.date("date"));
            }
            case "budgets" -> {
                owned(u,"categorias",f.id("categoryId"));
                db.update("""
                    insert into orcamentos(usuario_id,categoria_id,mes,valor) values(?,?,?,?)
                    on conflict(usuario_id,categoria_id,mes) do update set valor=excluded.valor
                    """,u,f.id("categoryId"),f.date("date").withDayOfMonth(1),f.money("amount"));
            }
            case "categories","category-update" -> {
                String name=f.text("name",100);
                if(db.queryForObject("select count(*) from categorias where usuario_id=? and lower(nome)=lower(?) and id<>?",
                        Integer.class,u,name,action.equals("categories")?0:f.id("id"))>0)
                    throw new Problem(409,"CATEGORY_EXISTS","Categoria já cadastrada.");
                String color=b.has("color")?f.text("color",7):"#108567";
                String kind=b.has("kind")?f.text("kind",10):"BOTH";
                String icon=b.has("icon")?f.text("icon",32):"Tag";
                check(color.matches("#[0-9a-fA-F]{6}") && Set.of("INCOME","EXPENSE","BOTH").contains(kind));
                long id;
                if(action.equals("categories")) id=insert("insert into categorias(usuario_id,nome,cor,icone,natureza) values(?,?,?,?,?)",u,name,color,icon,kind);
                else {
                    id=f.id("id"); owned(u,"categorias",id);
                    db.update("update categorias set nome=?,cor=?,icone=?,natureza=? where id=?",name,color,icon,kind,id);
                }
                return Map.of("id",id,"name",name);
            }
            case "archive-category" -> {
                owned(u,"categorias",f.id("id"));
                db.update("update categorias set arquivada=true where id=?",f.id("id"));
            }
            case "installments","recurrences" -> { return schedule(u,f,action.equals("recurrences")); }
            case "series-update" -> {
                owned(u,"series_financeiras",f.id("id"));
                owned(u,"categorias",f.id("categoryId"));
                db.update("update lancamentos set descricao=?,categoria_id=? where serie_id=? and usuario_id=?",
                        f.text("description",255),f.id("categoryId"),f.id("id"),u);
            }
            case "invoice-pay" -> {
                owned(u,"cartoes_credito",f.id("cardId"));
                owned(u,"contas_bancarias",f.id("accountId"));
                var month=f.date("date").withDayOfMonth(1);
                var amounts=db.queryForList("""
                    select valor from lancamentos l join series_financeiras s on l.serie_id=s.id
                    where l.usuario_id=? and s.cartao_id=? and l.data>=? and l.data<? and l.pendente for update of l
                    """,BigDecimal.class,u,f.id("cardId"),month,month.plusMonths(1));
                if(amounts.isEmpty() || amounts.stream().reduce(BigDecimal.ZERO,BigDecimal::add).compareTo(f.money("amount"))!=0)
                    throw new Problem(409,"INVOICE_CHANGED","Confira o saldo atual da fatura.");
                db.update("""
                    update lancamentos l set pendente=false,conta_id=? from series_financeiras s
                    where l.serie_id=s.id and l.usuario_id=? and s.cartao_id=? and l.data>=? and l.data<? and l.pendente
                    """,f.id("accountId"),u,f.id("cardId"),month,month.plusMonths(1));
            }
            case "delete" -> {
                owned(u,"lancamentos",f.id("id"));
                db.update("delete from lancamentos where usuario_id=? and id=?",u,f.id("id"));
            }
            case "batch" -> {
                var ids=b.path("ids");
                check(ids.isArray() && ids.size()>0 && ids.size()<=200 && b.path("pending").isBoolean());
                for(var id:ids) {
                    check(id.isIntegralNumber() && id.canConvertToLong());
                    owned(u,"lancamentos",id.asLong());
                    db.update("update lancamentos set pendente=? where id=?",b.get("pending").asBoolean(),id.asLong());
                }
            }
            default -> throw new Problem(404,"NOT_FOUND","Operação não encontrada.");
        }
        return Map.of("ok",true);
    }

    private Object schedule(long u, Fields f, boolean recurring) {
        int n=f.count("count",120);
        BigDecimal amount=f.money("amount");
        var purchase=f.date("date");
        String type=recurring?f.text("type",10):"EXPENSE";
        check(Set.of("INCOME","EXPENSE").contains(type));
        long account=f.id("accountId"), category=f.id("categoryId");
        owned(u,"contas_bancarias",account); owned(u,"categorias",category);
        Long card=f.body().has("cardId")?f.id("cardId"):null;
        LocalDate first=f.body().has("firstDue")?f.date("firstDue"):purchase;
        int day=first.getDayOfMonth();
        if(card!=null) {
            check(!recurring);
            owned(u,"cartoes_credito",card);
            var info=db.queryForMap("select * from cartoes_credito where id=?",card);
            day=(int)info.get("dia_vencimento");
            first=Schedule.firstDue(purchase,(int)info.get("dia_fechamento"),day);
            var used=db.queryForObject("""
                select coalesce(sum(l.valor),0) from lancamentos l join series_financeiras s on s.id=l.serie_id
                where s.cartao_id=? and l.pendente
                """,BigDecimal.class,card);
            if(used.add(amount).compareTo((BigDecimal)info.get("limite"))>0)
                throw new Problem(409,"LIMIT_EXCEEDED","Limite insuficiente.");
        }
        check(!first.isBefore(purchase) && (recurring || amount.movePointRight(2).compareTo(BigDecimal.valueOf(n))>=0));
        long series=insert("""
            insert into series_financeiras(usuario_id,cartao_id,compra,primeira,parcelas,total,recorrente)
            values(?,?,?,?,?,?,?)
            """,u,card,purchase,first,n,recurring?amount.multiply(BigDecimal.valueOf(n)):amount,recurring);
        for(int i=0;i<n;i++) db.update("""
            insert into lancamentos(usuario_id,conta_id,categoria_id,descricao,valor,data,tipo,forma_pagamento,pendente,serie_id,numero)
            values(?,?,?,?,?,?,?,?,true,?,?)
            """,u,account,category,f.text("description",255),recurring?amount:Schedule.part(amount,n,i),
                Schedule.day(YearMonth.from(first).plusMonths(i),day),type.equals("INCOME")?"ENTRADA":"SAIDA",
                card==null?"OUTRO":"CREDITO",series,i+1);
        return Map.of("id",series,"firstDue",first,"count",n);
    }
}
