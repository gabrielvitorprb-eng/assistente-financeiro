package com.gabriel.assistentefinanceiro.service;

import com.gabriel.assistentefinanceiro.config.Access;
import com.gabriel.assistentefinanceiro.dto.LancamentoRequest;
import com.gabriel.assistentefinanceiro.enums.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class MuseService {
    private final JdbcTemplate db;
    private final BankAccounts accounts;
    private final LancamentoService launches;
    private final CategoriaService categories;
    private final ObjectMapper json;

    public enum Type { INCOME, EXPENSE }
    public enum Status { PAID, PENDING }
    public record Creation(@NotNull Type type, @NotNull @Positive @Digits(integer=17, fraction=2) BigDecimal amount,
            @NotBlank @Size(max=255) String description, @Positive Long accountId,
            @NotNull @Positive Long categoryId, LocalDate date, @NotNull Status status) {}
    public record Entry(long id, Type type, BigDecimal amount, String description, long accountId,
            long categoryId, LocalDate date, Status status) {}
    public record Category(long id, String name) {}
    public record AccountBalance(long accountId, BigDecimal balance) {}
    public record Balance(BigDecimal total, List<AccountBalance> accounts) {}

    public static class Problem extends RuntimeException {
        public final int status;
        public final String code;

        public Problem(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }

    public List<Category> categories(long owner) {
        return categories.listar(owner).stream().map(c -> new Category(c.id(), c.nome())).toList();
    }

    public Balance balance(long owner) {
        var rows = db.query("""
                select a.id, a.inicial + coalesce((select sum(case when t.destino=a.id then t.valor else -t.valor end)
                from transferencias t where t.usuario_id=a.usuario_id and a.id in (t.origem,t.destino)),0) + coalesce(sum(case when l.tipo='ENTRADA' then l.valor else -l.valor end),0)
                from contas_bancarias a left join lancamentos l
                on l.usuario_id=a.usuario_id and (l.conta_id=a.id or (l.conta_id is null and a.padrao))
                and not coalesce(l.pendente,false)
                where a.usuario_id=? group by a.id order by a.id
                """, (r,i) -> new AccountBalance(r.getLong(1), r.getBigDecimal(2)), owner);
        return new Balance(rows.stream().map(AccountBalance::balance).reduce(BigDecimal.ZERO, BigDecimal::add), rows);
    }

    public List<Entry> transactions(long owner, LocalDate from, LocalDate to, int limit) {
        if (limit < 1 || limit > 200 || (from != null && to != null && from.isAfter(to))) {
            throw new Problem(400, "INVALID_FILTER", "Use from <= to e limit entre 1 e 200.");
        }
        return db.query("""
                select l.*, coalesce(l.conta_id,a.id) as account_id
                from lancamentos l join contas_bancarias a on a.usuario_id=l.usuario_id and a.padrao
                where l.usuario_id=? and l.data between coalesce(?, '-infinity'::date) and coalesce(?, 'infinity'::date)
                order by l.data desc,l.id desc limit ?
                """, ENTRY, owner, from, to, limit);
    }

    @Transactional
    public Entry create(long owner, UUID key, Creation request) {
        // Serialize concurrent deliveries across instances, including retries after key rotation.
        db.queryForObject("select id from usuarios where id=? for update", Long.class, owner);
        String fingerprint = Access.digest(json.writeValueAsString(request));
        var receipts = db.query("""
                select fingerprint,response_json from integration_receipts where usuario_id=? and idem_key=?
                """, (r,i) -> {
            if (!fingerprint.equals(r.getString(1))) {
                throw new Problem(409, "IDEMPOTENCY_CONFLICT", "Chave ja usada com outro conteudo.");
            }
            return json.readValue(r.getString(2), Entry.class);
        }, owner, key);
        if (!receipts.isEmpty()) return receipts.getFirst();

        BankAccounts.Account account = accounts.list(owner).stream()
                .filter(a -> request.accountId() == null ? a.isDefault() : a.id() == request.accountId())
                .findFirst().orElseThrow(() -> new Problem(404, "ACCOUNT_NOT_FOUND", "Conta nao encontrada."));
        if (categories(owner).stream().noneMatch(c -> c.id() == request.categoryId())) {
            throw new Problem(404, "CATEGORY_NOT_FOUND", "Categoria nao encontrada.");
        }
        LocalDate date = request.date() == null ? LocalDate.now(ZoneId.of("America/Sao_Paulo")) : request.date();
        var created = launches.criar(new LancamentoRequest(request.description(), request.amount(), date,
                request.type() == Type.INCOME ? TipoLancamento.ENTRADA : TipoLancamento.SAIDA,
                FormaPagamento.OUTRO, owner, request.categoryId(), request.status() == Status.PENDING, account.id()));
        Entry result = new Entry(created.id(), request.type(), created.valor(), created.descricao(),
                account.id(), created.categoriaId(), date, request.status());
        db.update("insert into integration_receipts values (?,?,?,?)",
                owner, key, fingerprint, json.writeValueAsString(result));
        return result;
    }
    private static final org.springframework.jdbc.core.RowMapper<Entry> ENTRY = (r,i) -> new Entry(r.getLong("id"), "ENTRADA".equals(r.getString("tipo")) ? Type.INCOME : Type.EXPENSE,
                r.getBigDecimal("valor"), r.getString("descricao"), r.getLong("account_id"),
                r.getLong("categoria_id"), r.getObject("data", LocalDate.class),
                r.getBoolean("pendente") ? Status.PENDING : Status.PAID);

    @Transactional
    public Entry patch(long owner, long id, TransactionPatch change, UUID key) {
        if (id <= 0) throw new Problem(400,"INVALID_REQUEST","Identificador inválido.");
        String fingerprint = Access.digest("PATCH/"+id+"/"+json.writeValueAsString(change));
        if (key != null) {
            db.queryForObject("select id from usuarios where id=? for update", Long.class, owner);
            var saved = db.query("select fingerprint,response_json from integration_receipts where usuario_id=? and idem_key=?",
                    (r,i) -> {
                        if (!fingerprint.equals(r.getString(1)))
                            throw new Problem(409,"IDEMPOTENCY_CONFLICT","Chave já usada com outro conteúdo.");
                        return json.readValue(r.getString(2), Entry.class);
                    },owner,key);
            if (!saved.isEmpty()) return saved.getFirst();
        }
        if (db.queryForList("select id from lancamentos where id=? and usuario_id=? for update",id,owner).isEmpty())
            throw new Problem(404,"TRANSACTION_NOT_FOUND","Lançamento não encontrado.");
        if (change.categoryId()!=null && db.queryForList(
                "select id from categorias where id=? and usuario_id=? for key share",change.categoryId(),owner).isEmpty())
            throw new Problem(404,"CATEGORY_NOT_FOUND","Categoria não encontrada.");
        if (change.accountId()!=null && db.queryForList(
                "select id from contas_bancarias where id=? and usuario_id=? for key share",change.accountId(),owner).isEmpty())
            throw new Problem(404,"ACCOUNT_NOT_FOUND","Conta não encontrada.");
        var result = db.queryForObject("""
                update lancamentos l set valor=coalesce(?,valor),descricao=coalesce(?,descricao),
                categoria_id=coalesce(?,categoria_id),conta_id=coalesce(?,conta_id),
                data=coalesce(?,data),pendente=coalesce(?,pendente)
                from contas_bancarias a where l.id=? and l.usuario_id=? and a.usuario_id=l.usuario_id and a.padrao
                returning l.*, coalesce(l.conta_id,a.id) as account_id
                """, ENTRY,change.amount(),change.description(),change.categoryId(),change.accountId(),change.date(),
                change.status()==null ? null : change.status()==Status.PENDING,id,owner);
        if (key!=null) db.update("insert into integration_receipts values (?,?,?,?)",
                owner,key,fingerprint,json.writeValueAsString(result));
        return result;
    }
}
