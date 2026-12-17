package com.gabriel.assistentefinanceiro.controller;

import com.gabriel.assistentefinanceiro.config.Access;
import com.gabriel.assistentefinanceiro.service.UsuarioService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/muse/keys")
@RequiredArgsConstructor
public class MuseKeysController {
    private static final Set<String> ALLOWED = Set.of(
            "balance:read",
            "accounts:read",
            "categories:read",
            "transactions:read",
            "transactions:create",
            "transactions:update",
            "cards:read",
            "invoices:read",
            "goals:read",
            "budgets:read",
            "installments:read",
            "summary:read",
            "due:read",
            "transfers:read",
            "accounts:create",
            "categories:create",
            "categories:update",
            "transactions:delete",
            "installments:create",
            "installments:update",
            "transfers:create",
            "cards:create",
            "cards:update",
            "invoices:pay",
            "imports:create","goals:create","goals:update","contributions:create","budgets:update","recurrences:create");
    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate db;
    private final UsuarioService users;
    private final PasswordEncoder encoder;

    public record Request(@NotEmpty Set<@NotBlank String> scopes, @NotBlank String password) {
        @Override public String toString() { return "Request[redacted]"; }
    }
    public record KeyInfo(UUID id, List<String> scopes, Instant createdAt, Instant lastUsedAt, Instant revokedAt) {}

    @GetMapping
    public List<KeyInfo> list(@RequestAttribute Long owner) {
        return db.query("""
                select public_id, scopes, created_at, last_used_at, revoked_at
                from integration_keys where usuario_id=? order by created_at desc
                """, (row, n) -> {
            var used = row.getTimestamp(4);
            var revoked = row.getTimestamp(5);
            return new KeyInfo(row.getObject(1, UUID.class), Arrays.asList((String[])row.getArray(2).getArray()),
                    row.getTimestamp(3).toInstant(), used == null ? null : used.toInstant(),
                    revoked == null ? null : revoked.toInstant());
        }, owner);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,String> issue(@RequestAttribute Long owner, @Valid @RequestBody Request request) {
        if (!db.queryForObject("select muse_ativo from usuarios where id=?",Boolean.class,owner))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (!ALLOWED.containsAll(request.scopes())) throw new IllegalArgumentException("Permissão inválida");
        if (request.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
                || !encoder.matches(request.password(), users.buscarPorId(owner).getSenha())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        UUID id = UUID.randomUUID();
        db.update("""
                insert into integration_keys(public_id,digest,usuario_id,scopes)
                values (?,?,?,string_to_array(?,','))
                """, id, Access.digest(secret), owner, String.join(",",request.scopes()));
        return Map.of("key",secret,"id",id.toString());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@RequestAttribute Long owner, @PathVariable UUID id) {
        if (db.update("""
                update integration_keys set revoked_at=coalesce(revoked_at,now())
                where public_id=? and usuario_id=?
                """,id,owner) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
