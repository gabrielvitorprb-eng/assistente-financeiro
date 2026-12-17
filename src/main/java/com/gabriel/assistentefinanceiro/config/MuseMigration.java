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

    public void applyScript(String file) {
        jdbcTemplate.execute("create table if not exists finora_schema(arquivo text primary key, sha256 text not null, aplicada timestamptz default now())");
        var resource=new ClassPathResource(file);
        try {
            String hash=Access.digest(resource.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
            var previous=jdbcTemplate.queryForList("select sha256 from finora_schema where arquivo=?",String.class,file);
            if(!previous.isEmpty()){
                if(!previous.getFirst().equals(hash)) throw new IllegalStateException("Migração alterada: "+file);
                return;
            }
            new ResourceDatabasePopulator(resource).execute(jdbcTemplate.getDataSource());
            jdbcTemplate.update("insert into finora_schema(arquivo,sha256) values(?,?)",file,hash);
        } catch(java.io.IOException e){throw new IllegalStateException("Migração indisponível",e);}
    }

    @Transactional
    public void apply() {
        applyScript("muse.sql");
        applyScript("V2__patch.sql");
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
