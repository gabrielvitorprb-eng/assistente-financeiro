package com.gabriel.assistentefinanceiro.controller;

import com.gabriel.assistentefinanceiro.dto.AuthRequest;
import com.gabriel.assistentefinanceiro.dto.UsuarioRegistroRequest;
import com.gabriel.assistentefinanceiro.dto.UsuarioResponse;
import com.gabriel.assistentefinanceiro.service.UsuarioService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.gabriel.assistentefinanceiro.config.Access;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    @org.springframework.beans.factory.annotation.Value("${FINORA_REQUIRE_VERIFIED:false}") private boolean strict;
    private final Access access;
    private final com.gabriel.assistentefinanceiro.config.Quota quota;

    public record Session(UsuarioResponse user, String token) {}

    private Session start(UsuarioResponse user) {
        return new Session(user, access.start(user.usuarioId()));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestHeader("Authorization") String header) {
        access.logout(header);
    }

    private final UsuarioService usuarioService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Session registrar(@Valid @RequestBody UsuarioRegistroRequest request) {
        if(strict && request.senha().length()<10) throw new IllegalArgumentException("Use pelo menos 10 caracteres.");
        quota.email("register",request.email());
        return start(usuarioService.registrarUsuario(request));
    }

    @PostMapping("/login")
    public Session login(@Valid @RequestBody AuthRequest request) {
        quota.email("login",request.email());
        return start(usuarioService.login(request));
    }
}
