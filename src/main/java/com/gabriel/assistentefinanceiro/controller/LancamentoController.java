package com.gabriel.assistentefinanceiro.controller;

import com.gabriel.assistentefinanceiro.dto.LancamentoRequest;
import com.gabriel.assistentefinanceiro.dto.LancamentoResponse;
import com.gabriel.assistentefinanceiro.service.LancamentoService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import com.gabriel.assistentefinanceiro.config.Access;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/lancamentos")
@RequiredArgsConstructor
public class LancamentoController {

    private final LancamentoService lancamentoService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LancamentoResponse criar(@RequestAttribute Long owner, @Valid @RequestBody LancamentoRequest request) {
        Access.require(owner, request.usuarioId());
        return lancamentoService.criar(request);
    }

    @GetMapping
    public List<LancamentoResponse> listar(@RequestAttribute Long owner, @RequestParam Long usuarioId) {
        Access.require(owner, usuarioId);
        return lancamentoService.listar(usuarioId);
    }

    @GetMapping("/{id}")
    public LancamentoResponse buscar(@RequestAttribute Long owner, @PathVariable Long id) {
        Access.require(owner, lancamentoService.buscar(id).usuarioId());
        return lancamentoService.buscar(id);
    }

    @PutMapping("/{id}")
    public LancamentoResponse atualizar(@RequestAttribute Long owner, @PathVariable Long id, @Valid @RequestBody LancamentoRequest request) {
        Access.require(owner, lancamentoService.buscar(id).usuarioId());
        Access.require(owner, request.usuarioId());
        return lancamentoService.atualizar(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@RequestAttribute Long owner, @PathVariable Long id) {
        Access.require(owner, lancamentoService.buscar(id).usuarioId());
        lancamentoService.excluir(id);
    }
}
