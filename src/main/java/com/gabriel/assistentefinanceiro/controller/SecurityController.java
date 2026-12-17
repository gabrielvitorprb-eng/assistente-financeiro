package com.gabriel.assistentefinanceiro.controller;

import com.gabriel.assistentefinanceiro.config.Access;
import com.gabriel.assistentefinanceiro.service.MuseService.Problem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import org.springframework.transaction.support.TransactionTemplate;
import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;
import com.gabriel.assistentefinanceiro.service.*;
import com.gabriel.assistentefinanceiro.config.Quota;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/security")
@Transactional
@RequiredArgsConstructor
public class SecurityController {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final Delivery delivery;
    private final Statements statements;
    private final Quota quota;
    private final ExecutorService recoveries;
    private final TransactionTemplate transactions;
    @Value("${FINORA_REQUIRE_VERIFIED:false}") private boolean required;
    private static final SecureRandom RANDOM=new SecureRandom();
    public record Email(@jakarta.validation.constraints.Email @NotBlank String email) {}
    public record Reset(@NotBlank String code,@NotBlank String password) {}
    public record Change(@NotBlank String current,@NotBlank String password) {}
    public record Removal(@NotBlank String password,@NotBlank String confirmation) {}

    private void verifyPassword(long owner,String password){
        var hash=db.queryForObject("select senha from usuarios where id=? for update",String.class,owner);
        if(password==null || password.getBytes(StandardCharsets.UTF_8).length>72 || !encoder.matches(password,hash))
            throw new Problem(403,"INVALID_PASSWORD","Senha incorreta.");
    }
    private void revoke(long owner) {
        db.update("delete from web_sessions where usuario_id=?",owner);
        db.update("delete from email_codes where usuario_id=?",owner);
        db.update("update integration_keys set revoked_at=now() where usuario_id=? and revoked_at is null",owner);
    }
    private void change(long owner,String password){
        if(password.length()<10 || password.getBytes(StandardCharsets.UTF_8).length>72)
            throw new Problem(400,"INVALID_PASSWORD","Use ao menos 10 caracteres e até 72 bytes.");
        db.update("update usuarios set senha=? where id=?",encoder.encode(password),owner);
        revoke(owner);
        db.update("insert into operacoes(usuario_id,acao,canal) values(?,'Senha alterada','Finora')",owner);
    }

    @PostMapping("/password")
    public Map<String,Boolean> password(@RequestAttribute Long owner,@Valid @RequestBody Change request){
        verifyPassword(owner,request.current());
        change(owner,request.password());
        return Map.of("ok",true);
    }
    @PostMapping("/sessions")
    public Map<String,Boolean> sessions(@RequestAttribute Long owner){
        db.update("delete from web_sessions where usuario_id=?",owner);
        return Map.of("ok",true);
    }

    @GetMapping
    public Map<String,Object> state(@RequestAttribute Long owner){
        return Map.of("verified",db.queryForObject("select verificado from usuarios where id=?",Boolean.class,owner),
                "mail",delivery.available(),"required",required,
                "sessions",db.queryForObject("select count(*) from web_sessions where usuario_id=? and expires_at>now()",Integer.class,owner));
    }
    public record Preferences(@NotBlank @Pattern(regexp="MANUAL|SMART|AUTO") String mode,@NotNull Boolean enabled,Boolean consent,String password) {}
    public enum Mode { MANUAL, SMART, AUTO }
    public record Undo(@Positive long batchId,@NotBlank String password) {}
    public record Address(@jakarta.validation.constraints.Email @NotBlank @Size(max=254) String email,@NotBlank String password) {}
    @PostMapping("/muse")
    public Map<String,Boolean> preferences(@RequestAttribute Long owner,@Valid @RequestBody Preferences request){
        var old=db.queryForMap("select autonomia,muse_ativo from usuarios where id=? for update",owner);
        if(request.enabled() && (!Boolean.TRUE.equals(old.get("muse_ativo")) ||
                Mode.valueOf(request.mode()).ordinal()>Mode.valueOf((String)old.get("autonomia")).ordinal())){
            verifyPassword(owner,request.password());
            if(!Boolean.TRUE.equals(request.consent())) throw new Problem(400,"CONSENT_REQUIRED","Confirme o compartilhamento e o nível escolhido.");
        }
        String mode=request.enabled()?request.mode():"MANUAL";
        db.update("update usuarios set autonomia=?,muse_ativo=? where id=?",mode,request.enabled(),owner);
        db.update("insert into preferencias_muse(usuario_id,modo,ativo) values(?,?,?)",owner,mode,request.enabled());
        if(!request.enabled()) db.update("update integration_keys set revoked_at=now() where usuario_id=? and revoked_at is null",owner);
        db.update("insert into operacoes(usuario_id,acao,canal) values(?,?,'Finora')",owner,request.enabled()?"Autonomia "+mode:"Muse desativado");
        return Map.of("ok",true);
    }
    @PostMapping("/undo")
    public Map<String,Boolean> undo(@RequestAttribute Long owner,@Valid @RequestBody Undo request){
        verifyPassword(owner,request.password());
        statements.undo(owner,request.batchId());
        return Map.of("ok",true);
    }
    @PostMapping("/address")
    public Map<String,Boolean> address(@RequestAttribute Long owner,@Valid @RequestBody Address request){
        verifyPassword(owner,request.password());
        String address=request.email().strip().toLowerCase(Locale.ROOT);
        checkAvailable(address);
        send(owner,address,"change");
        return Map.of("ok",true);
    }
    private void checkAvailable(String address){
        if(!db.queryForList("select id from usuarios where lower(email)=?",address).isEmpty())
            throw new Problem(409,"UNAVAILABLE","Este endereço não está disponível.");
    }
    @PostMapping("/confirm-address")
    public Map<String,Boolean> confirmAddress(@RequestAttribute Long owner,@RequestBody Map<String,String> body){
        lockAddress(owner);
        var codes=db.queryForList("delete from email_codes where usuario_id=? and motivo='change' and destino is not null and expira>clock_timestamp() and digest=? returning destino",
                String.class,owner,Access.digest(Objects.toString(body.get("code"),"")));
        if(codes.isEmpty())throw invalid();
        String address=codes.getFirst();
        checkAvailable(address);
        db.update("update usuarios set email=?,verificado=true where id=?",address,owner);
        revoke(owner);
        db.update("insert into operacoes(usuario_id,acao,canal) values(?,'E-mail alterado','Finora')",owner);
        return Map.of("ok",true);
    }

    private void send(long owner,String email,String purpose){
        if(!delivery.available()) throw delivery.unavailable();
        quota.email("send",email);
        byte[] random=new byte[32]; RANDOM.nextBytes(random);
        String code=Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        db.update("""
            insert into email_codes (digest,usuario_id,motivo,expira,destino) values(?,?,?,now()+interval '15 minutes',?)
            on conflict(usuario_id,motivo) do update set digest=excluded.digest,expira=excluded.expira,destino=excluded.destino
            """,Access.digest(code),owner,purpose,email);
        delivery.send(email,purpose,code);
    }
    private String lockAddress(long owner) {
        return db.queryForObject("select email from usuarios where id=? for update",String.class,owner);
    }

    @PostMapping("/verify")
    public Map<String,Boolean> verify(@RequestAttribute Long owner,@RequestBody Map<String,String> body){
        String code=body.get("code");
        String address=lockAddress(owner);
        if(code==null)send(owner,address,"verify");
        else {
            if(db.update("delete from email_codes where usuario_id=? and motivo='verify' and digest=? and destino=? and expira>clock_timestamp()",owner,Access.digest(code),address)!=1)
                throw invalid();
            db.update("update usuarios set verificado=true where id=?",owner);
        }
        return Map.of("ok",true);
    }
    @PostMapping("/forgot")
    public Map<String,Boolean> forgot(@Valid @RequestBody Email request){
        if(!delivery.available())throw delivery.unavailable();
        quota.email("forgot",request.email());
        String email=request.email().strip().toLowerCase(Locale.ROOT);
        // A consulta e o transporte não podem revelar a existência do perfil pelo tempo ou status HTTP.
        try {
            recoveries.execute(() -> {
                try {
                    transactions.executeWithoutResult(status -> {
                        var ids=db.queryForList("select id from usuarios where email=? and verificado for update",Long.class,email);
                        if(!ids.isEmpty())send(ids.getFirst(),email,"reset");
                    });
                } catch (RuntimeException failure) {
                    log.warn("recovery_delivery_failed");
                }
            });
        } catch (RejectedExecutionException full) {
            throw delivery.unavailable();
        }
        return Map.of("ok",true);
    }
    private Problem invalid(){return new Problem(400,"INVALID_CODE","Código inválido ou expirado.");}
    @PostMapping("/reset")
    public Map<String,Boolean> reset(@Valid @RequestBody Reset request){
        String digest=Access.digest(request.code());
        var ids=db.queryForList("""
                select u.id from usuarios u join email_codes c on c.usuario_id=u.id
                where c.motivo='reset' and c.digest=? and c.destino=u.email and u.verificado
                for update of u
                """,Long.class,digest);
        if(ids.isEmpty() || db.update("""
                delete from email_codes where usuario_id=? and motivo='reset' and digest=?
                and expira>clock_timestamp()
                """,ids.getFirst(),digest)!=1)throw invalid();
        change(ids.getFirst(),request.password());
        return Map.of("ok",true);
    }

    @PostMapping("/remove")
    public Map<String,Boolean> remove(@RequestAttribute Long owner,@Valid @RequestBody Removal request){
        if(!"EXCLUIR MINHA CONTA".equals(request.confirmation()))throw new Problem(400,"CONFIRMATION_REQUIRED","Confirme a exclusão.");
        verifyPassword(owner,request.password());
        // Legacy messages require a separate retention review. Never purge them on migration.
        if(Boolean.TRUE.equals(db.queryForObject("select to_regclass('mensagens_whatsapp') is not null",Boolean.class))
                && !db.queryForList("select id from mensagens_whatsapp where usuario_id=? limit 1",owner).isEmpty())
            throw new Problem(409,"RETENTION_REVIEW","Há registros históricos que exigem revisão para exclusão.");
        revoke(owner);
        db.update("delete from aportes where meta_id in(select id from metas where usuario_id=?)",owner);
        for(String table:List.of("operacoes","solicitacoes","integration_keys","integration_receipts","orcamentos","metas",
                "lancamentos","series_financeiras","transferencias","contas_bancarias","simulacoes_compra","contas_fixas",
                "cartoes_credito","rendas_mensais","categorias"))
            db.update("delete from "+table+" where usuario_id=?",owner);
        db.update("delete from usuarios where id=?",owner);
        return Map.of("ok",true);
    }
}
