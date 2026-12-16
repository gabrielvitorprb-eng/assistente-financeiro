package com.gabriel.assistentefinanceiro.config;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MuseMigration {
    private final JdbcTemplate jdbcTemplate;

    @Transactional
    public void apply() {
        new ResourceDatabasePopulator(
                new ClassPathResource("muse.sql"), new ClassPathResource("V2__patch.sql")).execute(jdbcTemplate.getDataSource());
        if (!Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                select exists(select from pg_constraint where conrelid='lancamentos'::regclass
                and conname='fk_conta_usuario')
                """, Boolean.class))) {
            jdbcTemplate.execute("""
                    alter table lancamentos add constraint fk_conta_usuario
                    foreign key (usuario_id, conta_id) references contas_bancarias(usuario_id,id) not valid
                    """);
        }
        jdbcTemplate.execute("alter table lancamentos validate constraint fk_conta_usuario");
        if (Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                select exists(select from usuarios u where not exists
                (select from contas_bancarias c where c.usuario_id=u.id and c.padrao))
                """, Boolean.class))) {
            throw new IllegalStateException("Usuário sem conta padrão. Verifique os nomes de contas antes de migrar.");
        }
    }
}
