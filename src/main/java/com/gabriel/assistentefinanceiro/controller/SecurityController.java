package com.gabriel.assistentefinanceiro.controller;

import com.gabriel.assistentefinanceiro.config.Access;
import com.gabriel.assistentefinanceiro.service.MuseService.Problem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/security")
@Transactional
@RequiredArgsConstructor
public class SecurityController {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final ObjectProvider<MailSender> senders;
    @Value("${FINORA_FROM:}") private String from;
    private static final SecureRandom RANDOM=new SecureRandom();
    public record Email(@jakarta.validation.constraints.Email @NotBlank String email) {}
    public record Reset(@NotBlank String code,@NotBlank String password) {}
    public record Change(@NotBlank String current,@NotBlank String password) {}
    public record Removal(@NotBlank String password,@NotBlank String confirmation) {}

    private void verifyPassword(long owner,String password){
        var hash=db.queryForObject("select senha from usuarios where id=? for update",String.class,owner);
        if(password.getBytes(StandardCharsets.UTF_8).length>72 || !encoder.matches(password,hash))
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
                "mail",!from.isBlank() && senders.getIfAvailable()!=null,
                "sessions",db.queryForObject("select count(*) from web_sessions where usuario_id=? and expires_at>now()",Integer.class,owner));
    }
    private MailSender sender(){
        var sender=senders.getIfAvailable();
        if(sender==null || from.isBlank()) throw new Problem(503,"MAIL_UNAVAILABLE","Envio de e-mail não configurado.");
        return sender;
    }
    private void send(long owner,String email,String purpose){
        var sender=sender();
        byte[] random=new byte[32]; RANDOM.nextBytes(random);
        String code=Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        db.update("""
            insert into email_codes values(?,?,?,now()+interval '15 minutes')
            on conflict(usuario_id,motivo) do update set digest=excluded.digest,expira=excluded.expira
            """,Access.digest(code),owner,purpose);
        SimpleMailMessage msg=new SimpleMailMessage();
        msg.setFrom(from); msg.setTo(email);
        msg.setSubject("Finora · "+(purpose.equals("reset")?"Redefinir senha":"Verificar e-mail"));
        msg.setText("Código pessoal válido por 15 minutos. Não compartilhe.\n"+code);
        try { sender.send(msg); }
        catch(MailException ex){ throw new Problem(503,"MAIL_UNAVAILABLE","Não foi possível enviar o e-mail."); }
    }
    @PostMapping("/verify")
    public Map<String,Boolean> verify(@RequestAttribute Long owner,@RequestBody Map<String,String> body){
        String code=body.get("code");
        if(code==null)send(owner,db.queryForObject("select email from usuarios where id=?",String.class,owner),"verify");
        else {
            if(db.update("delete from email_codes where usuario_id=? and motivo='verify' and digest=? and expira>now()",owner,Access.digest(code))!=1)
                throw invalid();
            db.update("update usuarios set verificado=true where id=?",owner);
        }
        return Map.of("ok",true);
    }
    @PostMapping("/forgot")
    public Map<String,Boolean> forgot(@Valid @RequestBody Email request){
        sender();
        String email=request.email().strip().toLowerCase(Locale.ROOT);
        var ids=db.queryForList("select id from usuarios where email=? and verificado",Long.class,email);
        if(!ids.isEmpty())send(ids.getFirst(),email,"reset");
        return Map.of("ok",true);
    }
    private Problem invalid(){return new Problem(400,"INVALID_CODE","Código inválido ou expirado.");}
    @PostMapping("/reset")
    public Map<String,Boolean> reset(@Valid @RequestBody Reset request){
        var ids=db.queryForList("delete from email_codes where motivo='reset' and digest=? and expira>now() returning usuario_id",
                Long.class,Access.digest(request.code()));
        if(ids.isEmpty())throw invalid();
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
