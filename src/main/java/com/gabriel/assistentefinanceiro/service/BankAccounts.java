package com.gabriel.assistentefinanceiro.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BankAccounts {
    public record Account(long id, String name, boolean isDefault) {}
    private final JdbcTemplate db;

    public void createDefault(long owner) {
        db.update("insert into contas_bancarias(usuario_id,nome,padrao) values (?,'Principal',true)", owner);
    }

    public List<Account> list(long owner) {
        return db.query("""
                select id,nome,padrao from contas_bancarias where usuario_id=? order by padrao desc,id
                """, (r,i) -> new Account(r.getLong(1), r.getString(2), r.getBoolean(3)), owner);
    }

    public Account create(long owner, String name) {
        var rows = db.query("""
                insert into contas_bancarias(usuario_id,nome) values (?,?)
                on conflict do nothing returning id,nome
                """, (r,i) -> new Account(r.getLong(1), r.getString(2), false), owner, name.strip());
        if (rows.isEmpty()) throw new IllegalArgumentException("Conta ja cadastrada");
        return rows.getFirst();
    }
}
